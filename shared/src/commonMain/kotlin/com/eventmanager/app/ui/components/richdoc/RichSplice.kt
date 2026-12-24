package com.eventmanager.app.ui.components.richdoc

import androidx.compose.ui.text.TextRange
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoDoc
import com.eventmanager.app.portal.info.InfoRun
import com.mohamedrejeb.richeditor.model.RichTextState

/**
 * Inserting blocks at the caret of one editor. A private-use character marks the caret while the
 * text goes through HTML, then is removed.
 */
object RichSplice {
    const val MARK = '\uE000'

    /**
     * Removes the selection and returns the document cut at the caret. The paragraph holding the
     * caret is split in two halves that keep its alignment and list.
     */
    fun split(state: RichTextState): Pair<List<InfoBlock>, List<InfoBlock>> {
        state.replaceSelectedText(MARK.toString())
        val blocks = InfoDocHtml.fromEditorHtml(state.toHtml())
        return cutAt(blocks) ?: (blocks to listOf(InfoBlock()))
    }

    /** Writes [before] + [inserted] + [after] and puts the caret right after the inserted text. */
    fun write(state: RichTextState, before: List<InfoBlock>, inserted: List<InfoBlock>, after: List<InfoBlock>) =
        writeMarked(state, join(before, inserted, after))

    /** Writes paragraphs that hold a [MARK] and puts the caret where the mark was. */
    internal fun writeMarked(state: RichTextState, blocks: List<InfoBlock>) {
        state.setHtml(InfoDocHtml.toEditorHtml(blocks))
        val at = state.annotatedString.text.indexOf(MARK)
        if (at >= 0) {
            state.removeTextRange(TextRange(at, at + 1))
            state.selection = TextRange(at)
        }
    }

    internal val markRun get() = InfoRun(MARK.toString())

    /** A paragraph made of [runs] with the alignment and list of [props]. */
    internal fun merged(props: InfoBlock, runs: List<InfoRun>) =
        InfoBlock(align = props.align, list = props.list, runs = InfoDoc.mergeRuns(runs.filter { it.text.isNotEmpty() }))

    /** The paragraph that had text keeps its alignment and list; an empty one takes the pasted one's. */
    internal fun propsFor(existing: InfoBlock, pasted: InfoBlock) = if (!existing.isBlank) existing else pasted

    /** The selected part of the document, with its formatting. [state] is left as it is. */
    fun selectionBlocks(state: RichTextState): List<InfoBlock> {
        val selection = state.selection
        if (selection.collapsed) return emptyList()
        val copy = RichTextState().apply { setHtml(state.toHtml()) }
        val length = copy.annotatedString.text.length
        val end = selection.max.coerceIn(0, length)
        val start = selection.min.coerceIn(0, end)
        copy.selection = TextRange(end)
        copy.addTextAtIndex(end, MARK.toString())
        copy.selection = TextRange(start)
        copy.addTextAtIndex(start, MARK.toString())
        val (_, rest) = cutAt(InfoDocHtml.fromEditorHtml(copy.toHtml())) ?: return emptyList()
        val (middle, _) = cutAt(rest) ?: return emptyList()
        return middle
    }

    /**
     * Joins pasted blocks with the two halves of the paragraph around the caret, the way text
     * editors do: the first pasted paragraph continues the text before the caret, the last one is
     * followed by the text after it. A paragraph that had text keeps its alignment and list.
     * [inserted] holds paragraphs only (tables are placed by the document model).
     */
    internal fun join(before: List<InfoBlock>, inserted: List<InfoBlock>, after: List<InfoBlock>): List<InfoBlock> {
        val mark = markRun
        val ins = inserted.filter { !it.isTable }.ifEmpty { listOf(InfoBlock()) }
        val head = before.lastOrNull() ?: InfoBlock()
        val tail = after.firstOrNull() ?: InfoBlock()
        val out = before.dropLast(1).toMutableList()
        if (ins.size == 1) {
            val original = if (!head.isBlank || !tail.isBlank) head else ins[0]
            out += merged(original, head.runs + ins[0].runs + mark + tail.runs)
        } else {
            out += merged(propsFor(head, ins.first()), head.runs + ins.first().runs)
            out += ins.subList(1, ins.lastIndex)
            out += merged(propsFor(tail, ins.last()), ins.last().runs + mark + tail.runs)
        }
        out += after.drop(1)
        return out
    }

    /** Cuts [blocks] at the first mark: the paragraph holding it becomes two. */
    internal fun cutAt(blocks: List<InfoBlock>): Pair<List<InfoBlock>, List<InfoBlock>>? {
        val index = blocks.indexOfFirst { !it.isTable && it.runs.any { run -> MARK in run.text } }
        if (index < 0) return null
        val block = blocks[index]
        val left = ArrayList<InfoRun>()
        val right = ArrayList<InfoRun>()
        var found = false
        for (run in block.runs) {
            val at = run.text.indexOf(MARK)
            when {
                found -> right += run
                at < 0 -> left += run
                else -> {
                    found = true
                    if (at > 0) left += run.copy(text = run.text.substring(0, at))
                    if (at + 1 < run.text.length) right += run.copy(text = run.text.substring(at + 1))
                }
            }
        }
        return (blocks.subList(0, index) + block.copy(runs = left)) to (listOf(block.copy(runs = right)) + blocks.drop(index + 1))
    }
}
