package com.eventmanager.app.ui.components.richdoc

import com.eventmanager.app.portal.info.InfoBlock
import java.awt.Color
import java.io.StringReader
import javax.swing.text.AttributeSet
import javax.swing.text.DefaultStyledDocument
import javax.swing.text.Element
import javax.swing.text.StyleConstants
import javax.swing.text.rtf.RTFEditorKit

/**
 * RTF (TextEdit, Pages, Word on some paths) read with Swing's RTF reader, then written as simple
 * HTML so it goes through the same rules as any other paste (body size, headings, colours).
 */
object RtfToInfo {
    private val bulletMarker = Regex("""^[•◦▪·\-–*]\t+""")
    private val numberMarker = Regex("""^\(?(\d{1,3}|[a-z])[.)]\t+""")

    fun convert(rtf: String): List<InfoBlock> {
        val doc = DefaultStyledDocument()
        RTFEditorKit().read(StringReader(rtf), doc, 0)
        return RichPaste.fromHtml(toHtml(doc))
    }

    private fun toHtml(doc: DefaultStyledDocument): String {
        val out = StringBuilder()
        var openList: String? = null
        val root = doc.defaultRootElement
        for (p in 0 until root.elementCount) {
            val para = root.getElement(p)
            val runs = (0 until para.elementCount).map { para.getElement(it) }
                .map { it to doc.getText(it.startOffset, it.endOffset - it.startOffset) }
            val full = runs.joinToString("") { it.second }.removeSuffix("\n")
            val list = when {
                bulletMarker.containsMatchIn(full) -> "ul"
                numberMarker.containsMatchIn(full) -> "ol"
                else -> null
            }
            if (list != openList) {
                openList?.let { out.append("</").append(it).append('>') }
                list?.let { out.append('<').append(it).append('>') }
                openList = list
            }
            val tag = if (list != null) "li" else "p"
            out.append('<').append(tag).append(" style=\"text-align:").append(align(para.attributes)).append("\">")
            var skip = list?.let { (if (it == "ul") bulletMarker else numberMarker).find(full)?.value?.length } ?: 0
            var wrote = false
            for ((element, raw) in runs) {
                var text = raw.replace("\n", "")
                if (skip > 0) {
                    val cut = minOf(skip, text.length)
                    text = text.substring(cut)
                    skip -= cut
                }
                if (text.isEmpty()) continue
                out.append(runHtml(element, text.replace('\t', ' ')))
                wrote = true
            }
            if (!wrote) out.append("<br>")
            out.append("</").append(tag).append('>')
        }
        openList?.let { out.append("</").append(it).append('>') }
        return out.toString()
    }

    private fun align(attrs: AttributeSet) = when (StyleConstants.getAlignment(attrs)) {
        StyleConstants.ALIGN_CENTER -> "center"
        StyleConstants.ALIGN_RIGHT -> "right"
        StyleConstants.ALIGN_JUSTIFIED -> "justify"
        else -> "left"
    }

    private fun runHtml(element: Element, text: String): String {
        val a = element.attributes
        val css = buildList {
            add("font-size:${StyleConstants.getFontSize(a)}pt")
            if (StyleConstants.isBold(a)) add("font-weight:700")
            if (StyleConstants.isItalic(a)) add("font-style:italic")
            val decoration = listOfNotNull(
                "underline".takeIf { StyleConstants.isUnderline(a) },
                "line-through".takeIf { StyleConstants.isStrikeThrough(a) },
            )
            if (decoration.isNotEmpty()) add("text-decoration:${decoration.joinToString(" ")}")
            if (a.isDefined(StyleConstants.Foreground)) {
                val c: Color = StyleConstants.getForeground(a)
                add("color:#%02x%02x%02x".format(c.red, c.green, c.blue))
            }
        }
        return "<span style=\"${css.joinToString(";")}\">${InfoDocHtml.escape(text)}</span>"
    }
}
