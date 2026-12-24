package com.eventmanager.app.ui.components.richdoc

import androidx.compose.runtime.Composable
import com.eventmanager.app.portal.info.InfoAlign
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoList

/** What the system clipboard holds, in the richest forms the platform gives. */
data class ClipContent(val html: String? = null, val rtf: String? = null, val text: String? = null) {
    /**
     * HTML first, then RTF, then plain text. RTF that carries no formatting at all (a PDF viewer's
     * copy, one paragraph per line) is read as plain text instead, so its lines are joined again.
     */
    fun toBlocks(rtfReader: ((String) -> List<InfoBlock>)?): List<InfoBlock> {
        if (!html.isNullOrBlank()) {
            val blocks = RichPaste.fromHtml(html)
            if (blocks.isNotEmpty() || text.isNullOrBlank()) return blocks
        }
        val rtfText = rtf
        if (!rtfText.isNullOrBlank() && rtfReader != null) {
            val blocks = runCatching { rtfReader(rtfText) }.getOrDefault(emptyList())
            val plain = blocks.none { it.isTable } && blocks.all { block ->
                block.list == InfoList.NONE &&
                    block.align == InfoAlign.L &&
                    block.runs.all { !it.b && !it.i && !it.u && !it.s && it.size == null && it.color == null && it.link == null }
            }
            if (blocks.isNotEmpty() && !(plain && !text.isNullOrBlank())) return blocks
        }
        return if (text.isNullOrEmpty()) emptyList() else RichPaste.fromPlainText(text)
    }
}

fun interface RichClipboardReader {
    /** Null when the clipboard holds no text at all. */
    fun read(): ClipContent?
}

@Composable
expect fun rememberRichClipboardReader(): RichClipboardReader

/** The platform's RTF reader, or null where there is none. */
expect fun rtfToBlocks(): ((String) -> List<InfoBlock>)?
