package com.eventmanager.app.ui.components.richdoc

import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoList
import com.eventmanager.app.portal.info.InfoRun
import com.mohamedrejeb.richeditor.model.RichTextState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RichSpliceTest {
    private fun p(text: String, list: InfoList = InfoList.NONE, b: Boolean = false) =
        InfoBlock(list = list, runs = listOf(InfoRun(text, b = b)))

    private fun state(vararg blocks: InfoBlock) = RichTextState().apply { setHtml(InfoDocHtml.toEditorHtml(blocks.toList())) }

    private fun RichTextState.blocks() = InfoDocHtml.fromEditorHtml(toHtml())

    private fun RichTextState.at(fragment: String) = annotatedString.text.indexOf(fragment).also { check(it >= 0) { fragment } }

    private fun paste(state: RichTextState, vararg inserted: InfoBlock) {
        val (before, after) = RichSplice.split(state)
        RichSplice.write(state, before, inserted.toList(), after)
    }

    @Test
    fun pasteReplacesSelection() {
        val s = state(p("Bonjour le monde"))
        val start = s.at("le ")
        s.selection = TextRange(start, start + 2)
        paste(s, p("X", b = true))
        val block = s.blocks().single()
        assertEquals("Bonjour X monde", block.text)
        assertTrue(block.runs.single { it.text == "X" }.b)
    }

    @Test
    fun pasteAtStartEndAndInEmpty() {
        val start = state(p("abc")).also { it.selection = TextRange(0) }
        paste(start, p("X"))
        assertEquals(listOf("Xabc"), start.blocks().map { it.text })

        val end = state(p("abc")).also { it.selection = TextRange(it.annotatedString.text.length) }
        paste(end, p("X"))
        assertEquals(listOf("abcX"), end.blocks().map { it.text })

        val empty = RichTextState()
        paste(empty, p("Un"), p("Deux"))
        assertEquals(listOf("Un", "Deux"), empty.blocks().map { it.text })
    }

    @Test
    fun pasteInsideListItemKeepsList() {
        val one = state(p("Puce1", InfoList.BULLET), p("Puce2", InfoList.BULLET))
        one.selection = TextRange(one.at("ce1"))
        paste(one, p("X"))
        assertEquals(listOf("PuXce1" to InfoList.BULLET, "Puce2" to InfoList.BULLET), one.blocks().map { it.text to it.list })

        val two = state(p("Puce1", InfoList.BULLET), p("Puce2", InfoList.BULLET))
        two.selection = TextRange(two.at("ce1"))
        paste(two, p("A"), p("B"))
        assertEquals(
            listOf("PuA" to InfoList.BULLET, "Bce1" to InfoList.BULLET, "Puce2" to InfoList.BULLET),
            two.blocks().map { it.text to it.list },
        )
    }

    @Test
    fun caretEndsAfterPastedText() {
        val s = state(p("abc"))
        s.selection = TextRange(1)
        paste(s, p("X"), p("YZ"))
        assertEquals(listOf("aX", "YZbc"), s.blocks().map { it.text })
        assertEquals(TextRange(s.at("bc")), s.selection)
    }

    @Test
    fun selectionBlocksKeepFormattingAndLeaveStateAlone() {
        val s = state(InfoBlock(runs = listOf(InfoRun("Un "), InfoRun("gras", b = true), InfoRun(" fin"))), p("Deux"))
        val html = s.toHtml()
        s.selection = TextRange(s.at("gras"), s.at("eux"))
        val copied = RichSplice.selectionBlocks(s)
        assertEquals(listOf("gras fin", "D"), copied.map { it.text })
        assertTrue(copied.first().runs.first().b)
        assertEquals(html, s.toHtml())
    }

    private class FakeClipboard(var text: String? = "plain") : ClipboardManager {
        var hasTextCalls = 0
        override fun getText(): AnnotatedString? = text?.let(::AnnotatedString)
        override fun setText(annotatedString: AnnotatedString) { text = annotatedString.text }
        override fun hasText(): Boolean { hasTextCalls++; return text != null }
    }

    @Test
    fun hasTextNeverReadsRichClipboard() {
        var reads = 0
        val outer = FakeClipboard()
        val clipboard = RichPasteClipboard(outer, { reads++; ClipContent(text = "x") }, onPaste = { true })
        assertTrue(clipboard.hasText())
        assertEquals(0, reads)
        assertEquals(1, outer.hasTextCalls)
    }

    @Test
    fun getTextReturnsNullWhenHandled() {
        val outer = FakeClipboard("plain")
        var received: ClipContent? = null
        val handled = RichPasteClipboard(outer, { ClipContent(html = "<b>x</b>", text = "x") }, onPaste = { received = it; true })
        assertNull(handled.getText())
        assertEquals("<b>x</b>", received?.html)

        val declined = RichPasteClipboard(outer, { ClipContent(text = "x") }, onPaste = { false })
        assertEquals("plain", declined.getText()?.text)
    }

    @Test
    fun ownCopyIsPastedWithItsFormatting() {
        val outer = FakeClipboard(null)
        var received: ClipContent? = null
        val copied = listOf(InfoBlock(runs = listOf(InfoRun("Gras", b = true))))
        val clipboard = RichPasteClipboard(
            outer,
            { outer.text?.let { ClipContent(text = it) } },
            onPaste = { received = it; true },
            onCopy = { copied },
        )
        clipboard.setText(AnnotatedString("Gras"))
        assertEquals("Gras", outer.text)
        clipboard.getText()
        assertEquals(copied, received?.toBlocks(null))

        outer.text = "Autre chose"
        clipboard.getText()
        assertEquals(listOf("Autre chose"), received?.toBlocks(null)?.map { it.text })
    }
}
