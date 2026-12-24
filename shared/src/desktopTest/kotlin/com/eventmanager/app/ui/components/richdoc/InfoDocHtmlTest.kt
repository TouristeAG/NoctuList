package com.eventmanager.app.ui.components.richdoc

import com.eventmanager.app.portal.info.InfoAlign
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoList
import com.eventmanager.app.portal.info.InfoRun
import com.mohamedrejeb.richeditor.model.RichTextState
import kotlin.test.Test
import kotlin.test.assertEquals

class InfoDocHtmlTest {
    private fun p(text: String, list: InfoList = InfoList.NONE) = InfoBlock(list = list, runs = listOf(InfoRun(text)))

    private fun roundTrip(blocks: List<InfoBlock>): List<InfoBlock> {
        val state = RichTextState()
        state.setHtml(InfoDocHtml.toEditorHtml(blocks))
        return InfoDocHtml.fromEditorHtml(state.toHtml())
    }

    @Test
    fun roundTripThroughRichTextState() {
        val blocks = listOf(
            InfoBlock(align = InfoAlign.C, runs = listOf(InfoRun("Titre", b = true, size = 28))),
            InfoBlock(
                runs = listOf(
                    InfoRun("Gras", b = true),
                    InfoRun(" italique", i = true),
                    InfoRun(" souligné", u = true),
                    InfoRun(" barré", s = true),
                    InfoRun(" orange", color = "#d33d1b"),
                    InfoRun(" grand", size = 24),
                    InfoRun(" combo", b = true, i = true, color = "#d33d1b", size = 20),
                    InfoRun(" lien", link = "https://noctuliste.ch"),
                    InfoRun(" fin"),
                ),
            ),
            p("Puce", InfoList.BULLET),
            p("Un", InfoList.NUMBER),
            p("Deux", InfoList.NUMBER),
            InfoBlock(align = InfoAlign.J, runs = listOf(InfoRun("Justifié"))),
        )
        assertEquals(blocks, roundTrip(blocks))
    }

    @Test
    fun emptyParagraphSurvives() {
        val blocks = listOf(p("A"), InfoBlock(), p("B"))
        assertEquals(blocks, roundTrip(blocks))
    }

    @Test
    fun symbolsAndEntitiesSurvive() {
        val blocks = listOf(p("é € Š α → ✓ ’ œ ß ñ ő & < > \" '"))
        assertEquals(blocks, roundTrip(blocks))
    }

    @Test
    fun boldLinkSurvives() {
        val blocks = listOf(InfoBlock(runs = listOf(InfoRun("Site", b = true, link = "https://a.ch"))))
        assertEquals(blocks, roundTrip(blocks))
    }

    @Test
    fun spaceBetweenStyledRunsSurvives() {
        val blocks = listOf(InfoBlock(runs = listOf(InfoRun("Gras", b = true), InfoRun(" "), InfoRun("italique", i = true))))
        assertEquals("Gras italique", roundTrip(blocks).single().text)
    }
}
