package com.eventmanager.app.ui.components.settings.certificate

import androidx.compose.ui.text.TextRange
import com.eventmanager.app.portal.certificate.CertAlign
import com.eventmanager.app.portal.certificate.CertParagraph
import com.eventmanager.app.portal.certificate.CertRun
import com.eventmanager.app.portal.certificate.CertSize
import com.eventmanager.app.portal.info.InfoAlign
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoList
import com.eventmanager.app.ui.components.richdoc.RichPaste
import com.eventmanager.app.ui.components.richdoc.RichSplice
import com.mohamedrejeb.richeditor.model.RichTextState
import kotlin.math.abs

/**
 * Pasted content for a certificate block, kept to what the certificate PDF prints: bold, italic,
 * underline, four sizes, alignment and bullets. Numbered items keep their number as text, a table
 * becomes one line per row.
 */
object CertificatePaste {
    private val sizes = listOf(12 to CertSize.SMALL, 16 to CertSize.NORMAL, 20 to CertSize.LARGE, 28 to CertSize.TITLE)

    /** The nearest certificate size; a size halfway between two takes the larger one. */
    fun certSize(px: Int): CertSize = sizes.minWith(compareBy<Pair<Int, CertSize>> { abs(it.first - px) }.thenByDescending { it.first }).second

    private fun align(align: InfoAlign) = when (align) {
        InfoAlign.L -> CertAlign.LEFT
        InfoAlign.C -> CertAlign.CENTER
        InfoAlign.R -> CertAlign.RIGHT
        InfoAlign.J -> CertAlign.JUSTIFY
    }

    /** The size most of the paragraph's text has. */
    private fun sizeOf(block: InfoBlock): CertSize {
        val px = block.runs.groupBy { it.size ?: RichPaste.BODY_PX }
            .maxByOrNull { (_, runs) -> runs.sumOf { it.text.trim().length } }?.key ?: RichPaste.BODY_PX
        return certSize(px)
    }

    fun toCertParagraphs(blocks: List<InfoBlock>): List<CertParagraph> {
        val out = ArrayList<CertParagraph>()
        var number = 0
        for (block in blocks) {
            if (block.isTable) {
                number = 0
                for (row in block.rows) {
                    val runs = ArrayList<CertRun>()
                    for (cell in row) {
                        val cellRuns = cell.paras.filter { !it.isBlank }.flatMapIndexed { i, para ->
                            (if (i > 0) listOf(CertRun(text = " ")) else emptyList()) + para.runs.map { CertRun(text = it.text, b = it.b, i = it.i, u = it.u) }
                        }
                        if (cellRuns.isEmpty()) continue
                        if (runs.isNotEmpty()) runs += CertRun(text = " · ")
                        runs += cellRuns
                    }
                    if (runs.isNotEmpty()) out += CertParagraph(runs = merge(runs))
                }
                continue
            }
            number = if (block.list == InfoList.NUMBER) number + 1 else 0
            val runs = block.runs.filter { it.text.isNotEmpty() }.map { CertRun(text = it.text, b = it.b, i = it.i, u = it.u) }
            out += CertParagraph(
                align = align(block.align),
                size = sizeOf(block),
                bullet = block.list == InfoList.BULLET,
                runs = merge(if (block.list == InfoList.NUMBER) listOf(CertRun(text = "$number. ")) + runs else runs),
            )
        }
        return out
    }

    private fun CertRun.isText() = variable.isEmpty() && gender.isEmpty()

    private fun merge(runs: List<CertRun>): List<CertRun> {
        val out = ArrayList<CertRun>(runs.size)
        for (run in runs) {
            if (run.isText() && run.text.isEmpty()) continue
            val prev = out.lastOrNull()
            if (prev != null && prev.isText() && run.isText() && prev.b == run.b && prev.i == run.i && prev.u == run.u) {
                out[out.lastIndex] = prev.copy(text = prev.text + run.text)
            } else {
                out += run
            }
        }
        return out
    }

    private fun CertParagraph.blank() = runs.all { it.isText() && it.text.isBlank() }

    private fun merged(props: CertParagraph, runs: List<CertRun>) = props.copy(runs = merge(runs))

    private fun propsFor(existing: CertParagraph, pasted: CertParagraph) = if (!existing.blank()) existing else pasted

    /**
     * Puts [blocks] at the caret of a certificate editor, replacing the selection, the caret after
     * them. Variables and agreements around the caret stay as they are.
     */
    fun paste(state: RichTextState, blocks: List<InfoBlock>, labelOf: (String) -> String = CertificateDocHtml::keyLabel) {
        val inserted = toCertParagraphs(blocks)
        if (inserted.isEmpty()) return
        val mark = CertRun(text = RichSplice.MARK.toString())
        state.replaceSelectedText(mark.text)
        val doc = CertificateDocHtml.fromHtml(state.toHtml(), labelOf)
        val (before, after) = cut(doc) ?: (doc to emptyList())
        val head = before.lastOrNull() ?: CertParagraph()
        val tail = after.firstOrNull() ?: CertParagraph()
        val joined = before.dropLast(1).toMutableList()
        if (inserted.size == 1) {
            val original = if (!head.blank() || !tail.blank()) head else inserted[0]
            joined += merged(original, head.runs + inserted[0].runs + mark + tail.runs)
        } else {
            joined += merged(propsFor(head, inserted.first()), head.runs + inserted.first().runs)
            joined += inserted.subList(1, inserted.lastIndex)
            joined += merged(propsFor(tail, inserted.last()), inserted.last().runs + mark + tail.runs)
        }
        joined += after.drop(1)
        state.setHtml(CertificateDocHtml.toHtml(joined, labelOf))
        val at = state.annotatedString.text.indexOf(RichSplice.MARK)
        if (at >= 0) {
            state.removeTextRange(TextRange(at, at + 1))
            state.selection = TextRange(at)
        }
    }

    /** Cuts at the mark; null when it went into a variable's label and was lost. */
    private fun cut(doc: List<CertParagraph>): Pair<List<CertParagraph>, List<CertParagraph>>? {
        val index = doc.indexOfFirst { p -> p.runs.any { it.isText() && RichSplice.MARK in it.text } }
        if (index < 0) return null
        val para = doc[index]
        val left = ArrayList<CertRun>()
        val right = ArrayList<CertRun>()
        var found = false
        for (run in para.runs) {
            val at = if (run.isText()) run.text.indexOf(RichSplice.MARK) else -1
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
        return (doc.subList(0, index) + para.copy(runs = left)) to (listOf(para.copy(runs = right)) + doc.drop(index + 1))
    }
}
