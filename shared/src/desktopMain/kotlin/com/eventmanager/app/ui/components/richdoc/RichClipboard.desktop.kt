package com.eventmanager.app.ui.components.richdoc

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.eventmanager.app.portal.info.InfoBlock
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.io.InputStream

private val rtfFlavor = DataFlavor("text/rtf;class=java.io.InputStream")

private fun Clipboard.readString(flavor: DataFlavor): String? =
    runCatching { if (isDataFlavorAvailable(flavor)) getData(flavor) as? String else null }.getOrNull()

private fun Clipboard.readRtf(): String? = runCatching {
    if (!isDataFlavorAvailable(rtfFlavor)) return@runCatching null
    // RTF is bytes: one char per byte, the reader decodes \'xx and \u escapes itself.
    (getData(rtfFlavor) as? InputStream)?.use { String(it.readBytes(), Charsets.ISO_8859_1) }
}.getOrNull()

@Composable
actual fun rememberRichClipboardReader(): RichClipboardReader = remember {
    RichClipboardReader {
        val clipboard = runCatching { Toolkit.getDefaultToolkit().systemClipboard }.getOrNull() ?: return@RichClipboardReader null
        val text = clipboard.readString(DataFlavor.stringFlavor)
        val html = clipboard.readString(DataFlavor.allHtmlFlavor)
        val rtf = if (html.isNullOrBlank()) clipboard.readRtf() else null
        if (text == null && html == null && rtf == null) null else ClipContent(html = html, rtf = rtf, text = text)
    }
}

actual fun rtfToBlocks(): ((String) -> List<InfoBlock>)? = RtfToInfo::convert
