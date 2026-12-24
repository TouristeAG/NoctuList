package com.eventmanager.app.ui.components.richdoc

import com.eventmanager.app.portal.info.InfoAlign
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoList
import com.eventmanager.app.portal.info.InfoRun

/**
 * Paragraph blocks to and from the HTML the rich text editor (compose-rich-editor) reads and
 * writes. Tables never go through here: each cell is its own editor.
 */
object InfoDocHtml {
    fun toEditorHtml(paragraphs: List<InfoBlock>): String {
        val out = StringBuilder()
        var openList: InfoList = InfoList.NONE
        fun closeList() {
            when (openList) {
                InfoList.BULLET -> out.append("</ul>")
                InfoList.NUMBER -> out.append("</ol>")
                InfoList.NONE -> Unit
            }
            openList = InfoList.NONE
        }
        for (block in paragraphs) {
            if (block.isTable) continue
            val list = if (block.isBlank) InfoList.NONE else block.list
            if (list != openList) {
                closeList()
                when (list) {
                    InfoList.BULLET -> out.append("<ul>")
                    InfoList.NUMBER -> out.append("<ol>")
                    InfoList.NONE -> Unit
                }
                openList = list
            }
            val tag = if (list == InfoList.NONE) "p" else "li"
            // Always written: the editor copies the previous paragraph's alignment when none is given.
            out.append('<').append(tag).append(" style=\"text-align:").append(alignCss(block.align)).append("\">")
            if (block.isBlank) out.append("<br>") else editorRuns(block.runs).forEach { out.append(runHtml(it)) }
            out.append("</").append(tag).append('>')
        }
        closeList()
        return out.toString()
    }

    fun fromEditorHtml(html: String): List<InfoBlock> = RichPaste.fromEditorHtml(html)

    /**
     * The editor drops any text made only of spaces, so a run of spaces joins its neighbour
     * (the previous one, or the next one at the start of a paragraph).
     */
    private fun editorRuns(runs: List<InfoRun>): List<InfoRun> {
        val out = ArrayList<InfoRun>(runs.size)
        var carried = ""
        for (run in runs) {
            if (run.text.isEmpty()) continue
            if (run.text.isBlank()) {
                if (out.isEmpty()) carried += run.text else out[out.lastIndex] = out.last().let { it.copy(text = it.text + run.text) }
                continue
            }
            out += if (carried.isEmpty()) run else run.copy(text = carried + run.text)
            carried = ""
        }
        return out
    }

    private fun alignCss(align: InfoAlign) = when (align) {
        InfoAlign.L -> "left"
        InfoAlign.C -> "center"
        InfoAlign.R -> "right"
        InfoAlign.J -> "justify"
    }

    private fun runHtml(run: InfoRun): String {
        if (run.text.isEmpty()) return ""
        var s = escapeText(run.text)
        run.link?.let { s = "<a href=\"${escape(it)}\">$s</a>" }
        val css = buildList {
            run.color?.let { add("color:$it") }
            run.size?.let { add("font-size:${it}px") }
        }
        if (css.isNotEmpty()) s = "<span style=\"${css.joinToString(";")}\">$s</span>"
        if (run.s) s = "<s>$s</s>"
        if (run.u) s = "<u>$s</u>"
        if (run.i) s = "<i>$s</i>"
        if (run.b) s = "<b>$s</b>"
        return s
    }

    /**
     * Text for the editor's parser, which also drops a space caught between two entities: only `<`
     * is always escaped, `&` only where it could start an entity, `>` and quotes stay as they are.
     */
    private fun escapeText(s: String) =
        s.replace(Regex("&(?=[a-zA-Z#])"), "&amp;").replace("<", "&lt;")

    internal fun escape(s: String) =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
