package com.eventmanager.app.ui.components.richdoc

import androidx.compose.ui.text.TextRange
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoCell
import com.eventmanager.app.portal.info.InfoDoc
import com.eventmanager.app.portal.info.InfoRun
import com.mohamedrejeb.richeditor.model.RichTextState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RichDocEditorModelTest {
    private fun p(text: String) = InfoBlock(runs = listOf(InfoRun(text)))

    private fun table(vararg rows: List<String>) = InfoBlock(
        t = InfoBlock.TABLE,
        widths = List(rows.first().size) { 1f / rows.first().size },
        rows = rows.map { row -> row.map { InfoCell(listOf(p(it))) } },
    )

    private fun RichTextState.at(fragment: String) = annotatedString.text.indexOf(fragment).also { check(it >= 0) { fragment } }

    private fun RichDocEditorModel.text(index: Int) = assertIs<DocSegment.Text>(segments[index]).state

    private fun RichDocEditorModel.table(index: Int) = assertIs<DocSegment.Table>(segments[index])

    private fun RichDocEditorModel.texts() = toDoc().blocks.map { if (it.isTable) "#table" else it.text }

    private fun modelWithCaret(text: String, fragment: String): RichDocEditorModel {
        val model = RichDocEditorModel(InfoDoc(blocks = listOf(p(text))))
        val state = model.text(0)
        state.selection = TextRange(state.at(fragment))
        model.active = state
        return model
    }

    @Test
    fun insertTableSplitsTextAtCaret() {
        val model = modelWithCaret("avantapres", "apres")
        model.insertTable(2, 3)
        assertEquals(3, model.segments.size)
        assertEquals("avant", model.toDoc().blocks.first().text)
        val table = model.table(1)
        assertEquals(2, table.rows.size)
        assertEquals(3, table.rows[0].size)
        assertEquals("apres", InfoDocHtml.fromEditorHtml(model.text(2).toHtml()).single().text)
        assertEquals(CellRef(1, 0, 0), model.activeCell)
        assertSame(table.rows[0][0], model.active)
    }

    @Test
    fun rowAndColumnEditing() {
        val model = modelWithCaret("ab", "b")
        model.insertTable(2, 2)
        model.addColumn(right = true)
        model.addRow(below = true)
        val table = model.table(1)
        assertEquals(3, table.rows.size)
        assertTrue(table.rows.all { it.size == 3 })
        assertEquals(1f, table.widths.sum(), 0.001f)
        assertEquals(CellRef(1, 0, 0), model.activeCell)

        model.removeColumn()
        model.removeRow()
        assertEquals(2, table.rows.size)
        assertTrue(table.rows.all { it.size == 2 })
        assertEquals(1f, table.widths.sum(), 0.001f)

        assertFalse(table.header.value)
        model.toggleHeader()
        assertTrue(table.header.value)
    }

    @Test
    fun removeTableMergesSurroundingText() {
        val model = RichDocEditorModel(InfoDoc(blocks = listOf(p("Un"), table(listOf("A", "B")), p("Deux"))))
        assertEquals(3, model.segments.size)
        model.activeCell = CellRef(1, 0, 0)
        model.removeTable()
        assertEquals(1, model.segments.size)
        assertEquals(listOf("Un", "Deux"), model.texts())
    }

    @Test
    fun undoAfterPasteRestoresPreviousDocInOneStep() {
        val model = modelWithCaret("abcdef", "def")
        val original = model.toDoc()
        model.paste(model.text(0), listOf(p("X"), table(listOf("A", "B")), p("Y")))
        assertEquals(listOf("abcX", "#table", "Ydef"), model.texts())
        model.undo()
        assertEquals(original, model.toDoc())
        assertEquals(1, model.segments.size)
    }

    @Test
    fun undoAfterInsertTable() {
        val model = modelWithCaret("abc", "c")
        val original = model.toDoc()
        model.insertTable(1, 1)
        model.table(1).rows[0][0].setHtml("<p>cellule</p>")
        model.checkpoint()
        model.undo()
        assertEquals(3, model.segments.size)
        model.undo()
        assertEquals(original, model.toDoc())
        assertEquals(1, model.segments.size)
    }

    @Test
    fun redoReappliesChange() {
        val model = modelWithCaret("abc", "c")
        model.paste(model.text(0), listOf(p("X")))
        val pasted = model.toDoc()
        model.undo()
        assertTrue(model.canRedo)
        model.redo()
        assertEquals(pasted, model.toDoc())
        assertFalse(model.canRedo)
    }

    @Test
    fun typingIsUndoneAfterCheckpoint() {
        val model = modelWithCaret("abc", "c")
        val original = model.toDoc()
        model.text(0).setHtml("<p>abcd</p>")
        model.undo()
        assertEquals(original, model.toDoc())
    }

    @Test
    fun blankSegmentsDroppedOnSave() {
        val model = RichDocEditorModel(InfoDoc())
        model.active = model.text(0)
        model.insertTable(2, 2)
        assertEquals(3, model.segments.size)
        assertTrue(model.toDoc().isEmpty())
        model.table(1).rows[1][1].setHtml("<p>x</p>")
        assertEquals(listOf("#table"), model.texts())
    }

    @Test
    fun tabInLastCellAddsRow() {
        val model = modelWithCaret("ab", "b")
        model.insertTable(1, 2)
        val second = assertNotNull(model.nextCell(backwards = false))
        assertSame(model.table(1).rows[0][1], second)
        assertEquals(CellRef(1, 0, 1), model.activeCell)
        val added = assertNotNull(model.nextCell(backwards = false))
        assertEquals(2, model.table(1).rows.size)
        assertSame(model.table(1).rows[1][0], added)
        assertSame(model.table(1).rows[0][1], model.nextCell(backwards = true))
    }

    @Test
    fun tablePastedInCellBecomesText() {
        val model = modelWithCaret("ab", "b")
        model.insertTable(1, 1)
        val cell = model.table(1).rows[0][0]
        model.paste(cell, listOf(table(listOf("A", "B"), listOf("C", "D"))))
        assertEquals(listOf("A · B", "C · D"), InfoDocHtml.fromEditorHtml(cell.toHtml()).map { it.text })
        assertEquals(3, model.segments.size)
    }

    @Test
    fun historyIgnoresRepeatsAndCaps() {
        val history = RichHistory<Int>(max = 3)
        history.record(1)
        history.record(1)
        history.record(2)
        history.record(3)
        history.record(4)
        assertEquals(3, history.undo(4))
        assertEquals(2, history.undo(3))
        assertEquals(null, history.undo(2))
        assertEquals(3, history.redo(2))
    }
}
