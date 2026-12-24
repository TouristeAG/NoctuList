package com.eventmanager.app.ui.certificate

import androidx.compose.ui.text.TextRange
import com.eventmanager.app.portal.certificate.CertParagraph
import com.eventmanager.app.portal.certificate.CertRun
import com.eventmanager.app.portal.certificate.CertSize
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoCell
import com.eventmanager.app.portal.info.InfoList
import com.eventmanager.app.portal.info.InfoRun
import com.eventmanager.app.ui.components.settings.certificate.CertificateDocHtml
import com.eventmanager.app.ui.components.settings.certificate.CertificatePaste
import com.mohamedrejeb.richeditor.model.RichTextState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CertificatePasteTest {
    private fun p(text: String, list: InfoList = InfoList.NONE, size: Int? = null, b: Boolean = false) =
        InfoBlock(list = list, runs = listOf(InfoRun(text, b = b, size = size)))

    @Test
    fun numberedListKeepsNumbersAsText() {
        val out = CertificatePaste.toCertParagraphs(listOf(p("Un", InfoList.NUMBER), p("Deux", InfoList.NUMBER), p("Puce", InfoList.BULLET)))
        assertEquals(listOf("1. Un", "2. Deux", "Puce"), out.map { para -> para.runs.joinToString("") { it.text } })
        assertEquals(listOf(false, false, true), out.map { it.bullet })
    }

    @Test
    fun tableRowsBecomeLines() {
        val table = InfoBlock(
            t = InfoBlock.TABLE,
            rows = listOf(
                listOf(InfoCell(listOf(p("A"))), InfoCell(listOf(p("B")))),
                listOf(InfoCell(listOf(p("C"))), InfoCell()),
            ),
        )
        val out = CertificatePaste.toCertParagraphs(listOf(table))
        assertEquals(listOf("A · B", "C"), out.map { para -> para.runs.joinToString("") { it.text } })
    }

    @Test
    fun sizesSnapToFour() {
        val out = CertificatePaste.toCertParagraphs(listOf(p("a", size = 32), p("b", size = 18), p("c"), p("d", size = 12), p("e", size = 24)))
        assertEquals(listOf(CertSize.TITLE, CertSize.LARGE, CertSize.NORMAL, CertSize.SMALL, CertSize.TITLE), out.map { it.size })
    }

    @Test
    fun colorsAndLinksDropped() {
        val block = InfoBlock(runs = listOf(InfoRun("rouge", color = "#d33d1b", s = true), InfoRun(" lien", link = "https://a.ch", b = true)))
        val runs = CertificatePaste.toCertParagraphs(listOf(block)).single().runs
        assertEquals(listOf(CertRun(text = "rouge"), CertRun(text = " lien", b = true)), runs)
    }

    @Test
    fun pasteKeepsVariablesAround() {
        val state = RichTextState()
        state.setHtml(
            CertificateDocHtml.toHtml(
                listOf(CertParagraph(runs = listOf(CertRun(text = "Bonjour "), CertRun(variable = "firstName"), CertRun(text = " !")))),
            ),
        )
        val text = state.annotatedString.text
        state.selection = TextRange(text.length)
        CertificatePaste.paste(state, listOf(p("Merci", b = true), p("Suite")))
        val back = CertificateDocHtml.fromHtml(state.toHtml())
        assertEquals(2, back.size)
        assertTrue(back[0].runs.any { it.variable == "firstName" })
        assertTrue(back[0].runs.any { it.text == "Merci" && it.b })
        assertEquals("Suite", back[1].runs.joinToString("") { it.text })
        assertEquals(TextRange(state.annotatedString.text.length), state.selection)
    }
}
