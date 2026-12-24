package com.eventmanager.app.ui.components.richdoc

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.text.AnnotatedString
import com.eventmanager.app.portal.info.InfoBlock

/**
 * What this app last copied, with its formatting: the system clipboard only gets the plain text
 * from Compose, so a copy and paste inside the app would otherwise lose bold, sizes and links.
 */
internal object OwnCopy {
    private var text: String? = null
    private var blocks: List<InfoBlock>? = null

    private fun key(s: String) = s.replace("\r\n", "\n").trimEnd()

    fun remember(copiedText: String, copiedBlocks: List<InfoBlock>?) {
        text = key(copiedText)
        blocks = copiedBlocks?.takeIf { it.isNotEmpty() }
    }

    /** The blocks of the last own copy, when the clipboard still holds that copy. */
    fun matching(clipboardText: String?): List<InfoBlock>? =
        blocks?.takeIf { clipboardText != null && key(clipboardText) == text }
}

/**
 * The clipboard the rich editor sees. A paste ([getText]) first offers the clipboard's rich content
 * to [onPaste]; when it is handled, the editor gets null and pastes nothing itself.
 * [hasText] never reads the rich content: menus and the Android toolbar call it only to decide
 * whether to show "Paste".
 */
class RichPasteClipboard(
    private val outer: ClipboardManager,
    private val reader: RichClipboardReader,
    private val onPaste: (ClipContent) -> Boolean,
    private val onCopy: () -> List<InfoBlock>? = { null },
) : ClipboardManager {
    override fun getText(): AnnotatedString? {
        val content = runCatching { reader.read() }.getOrNull()
        if (content != null) {
            val own = OwnCopy.matching(content.text)
            if (onPaste(if (own != null) content.copy(blocks = own) else content)) return null
        }
        return outer.getText()
    }

    override fun setText(annotatedString: AnnotatedString) {
        outer.setText(annotatedString)
        OwnCopy.remember(annotatedString.text, runCatching { onCopy() }.getOrNull())
    }

    override fun hasText(): Boolean = outer.hasText()

    override fun getClip(): ClipEntry? = outer.getClip()

    override fun setClip(clipEntry: ClipEntry?) = outer.setClip(clipEntry)

    override val nativeClipboard: NativeClipboard get() = outer.nativeClipboard
}

/** Gives the editors inside [content] the paste-aware clipboard. */
@Composable
fun RichPasteScope(
    onPaste: (ClipContent) -> Boolean,
    onCopy: () -> List<InfoBlock>? = { null },
    content: @Composable () -> Unit,
) {
    val outer = LocalClipboardManager.current
    val reader = rememberRichClipboardReader()
    val paste = rememberUpdatedState(onPaste)
    val copy = rememberUpdatedState(onCopy)
    val clipboard = remember(outer, reader) {
        RichPasteClipboard(outer, reader, { paste.value(it) }, { copy.value() })
    }
    CompositionLocalProvider(LocalClipboardManager provides clipboard, content = content)
}
