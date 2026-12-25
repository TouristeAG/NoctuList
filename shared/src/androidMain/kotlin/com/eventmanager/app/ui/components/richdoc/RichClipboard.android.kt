package com.eventmanager.app.ui.components.richdoc

import android.content.ClipboardManager
import android.content.Context
import android.text.Html
import android.text.Spanned
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.eventmanager.app.portal.info.InfoBlock

@Composable
actual fun rememberRichClipboardReader(): RichClipboardReader {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        RichClipboardReader {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val item = runCatching { manager?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0) }.getOrNull()
                ?: return@RichClipboardReader null
            val raw = item.text
            val html = item.htmlText
                ?: (raw as? Spanned)?.let { Html.toHtml(it, Html.TO_HTML_PARAGRAPH_LINES_INDIVIDUAL) }
            val text = raw?.toString() ?: runCatching { item.coerceToText(context)?.toString() }.getOrNull()
            if (html == null && text == null) null else ClipContent(html = html, text = text)
        }
    }
}

actual fun rtfToBlocks(): ((String) -> List<InfoBlock>)? = null
