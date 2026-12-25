package com.eventmanager.app.ui.components.richdoc

import com.eventmanager.app.portal.info.InfoAlign
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoList
import com.eventmanager.app.portal.info.InfoRun
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RichPasteTest {
    private fun paragraphs(blocks: List<InfoBlock>) = blocks.filter { !it.isTable && !it.isBlank }
    private fun allRuns(blocks: List<InfoBlock>): List<InfoRun> = blocks.flatMap { b ->
        if (b.isTable) b.rows.flatten().flatMap { allRuns(it.paras) } else b.runs
    }
    private fun cellText(table: InfoBlock, row: Int, col: Int) = table.rows[row][col].paras.joinToString("\n") { it.text }

    @Test
    fun googleDocsKeepsBoldSizesAndTable() {
        val blocks = RichPaste.fromHtml(PasteFixtures.GOOGLE_DOCS)
        val paras = paragraphs(blocks)
        val title = paras[0]
        assertEquals("Avantages bénévoles", title.text)
        assertTrue(title.runs.all { it.b && it.size == 28 })

        val body = paras[1]
        assertEquals("Chaque shift donne droit à une entrée gratuite.", body.text)
        assertEquals(listOf(false, true, false), body.runs.map { it.b })
        assertTrue(body.runs.all { it.size == null })

        val table = blocks.single { it.isTable }
        assertEquals(3, table.rows.size)
        assertTrue(table.rows.all { it.size == 3 })
        assertFalse(table.header)
        assertEquals(listOf(0.25f, 0.25f, 0.5f), table.widths)
        assertEquals("Rang", cellText(table, 0, 0))
        assertTrue(table.rows[0][0].paras[0].runs.all { it.b })
        assertEquals("+1", cellText(table, 1, 1))

        val bullet = paras.single { it.list == InfoList.BULLET }
        assertEquals("Rabais au bar", bullet.text)

        val link = paras.last().runs.single()
        assertEquals("Notre site", link.text)
        assertEquals("https://noctuliste.ch/", link.link)
        assertFalse(link.u)
        assertNull(link.color)

        assertTrue(allRuns(blocks).all { it.color == null })
    }

    @Test
    fun wordBulletsAndNumbersBecomeLists() {
        val blocks = RichPaste.fromHtml(PasteFixtures.WORD_MAC)
        val items = paragraphs(blocks).filter { it.list != InfoList.NONE }
        assertEquals(listOf("Entrée gratuite", "Rabais de 50%", "Faire un shift", "Scanner sa carte"), items.map { it.text })
        assertEquals(listOf(InfoList.BULLET, InfoList.BULLET, InfoList.NUMBER, InfoList.NUMBER), items.map { it.list })
        val texts = paragraphs(blocks).map { it.text }
        assertTrue(texts.none { "Cambria" in it || "Font Definitions" in it || "AllowPNG" in it })

        val sentence = paragraphs(blocks)[1]
        assertEquals("Les bénévoles reçoivent : une entrée et un rabais.", sentence.text)
        assertTrue(sentence.runs.single { it.text == "une entrée" }.b)
        assertTrue(sentence.runs.single { it.text == "un rabais" }.i)

        val table = blocks.single { it.isTable }
        assertEquals(listOf(0.5f, 0.5f), table.widths)
        assertEquals("+1", cellText(table, 1, 1))
        assertEquals("#c00000", table.rows[1][1].paras[0].runs.single().color)
    }

    @Test
    fun wordTitleBecomesBigBold() {
        val title = paragraphs(RichPaste.fromHtml(PasteFixtures.WORD_MAC))[0]
        assertEquals("Règlement des avantages", title.text)
        assertTrue(title.runs.all { it.b && it.size == 28 })
    }

    @Test
    fun wordWindowsSizesNestedListsAndHiddenText() {
        val paras = paragraphs(RichPaste.fromHtml(PasteFixtures.WORD_WINDOWS))
        assertEquals("Les rangs", paras[0].text)
        assertTrue(paras[0].runs.all { it.b && (it.size ?: 16) >= 24 })
        val sized = paras[1].runs
        assertEquals(18, sized.single { it.text == "Texte plus grand" }.size)
        assertNull(sized.single { it.text == " et texte normal." }.size)
        val items = paras.filter { it.list == InfoList.BULLET }
        assertEquals(listOf("Premier point", "Sous-point"), items.map { it.text })
        assertTrue(paras.none { "caché" in it.text })
        assertEquals("Visible", paras.last().text)
    }

    @Test
    fun libreOfficeHeadingsAndFontColor() {
        val blocks = RichPaste.fromHtml(PasteFixtures.LIBRE_OFFICE)
        val paras = paragraphs(blocks)
        assertEquals("Les rangs", paras[0].text)
        assertTrue(paras[0].runs.all { it.b && it.size == 24 })
        assertEquals("#c9211e", paras[1].runs.single { it.text == "Important" }.color)
        assertTrue(paras[1].runs.single { it.text == "attentivement" }.u)
        val numbered = paras.filter { it.list == InfoList.NUMBER }
        assertEquals(listOf("Premier", "Deuxième"), numbered.map { it.text })
        assertTrue(numbered[1].runs.single().s)
        val afterImage = paras.single { it.text == "Après image" }
        assertEquals(InfoAlign.C, afterImage.align)
    }

    @Test
    fun mergedCellsAreSplit() {
        val table = RichPaste.fromHtml(PasteFixtures.LIBRE_OFFICE).single { it.isTable }
        assertEquals(listOf(0.5f, 0.5f), table.widths)
        assertEquals(2, table.rows[1].size)
        assertEquals("Fusion", cellText(table, 1, 0))
        assertEquals("", cellText(table, 1, 1))
    }

    @Test
    fun rowspanCellsAreSplit() {
        val table = RichPaste.fromHtml(PasteFixtures.ROWSPAN).single { it.isTable }
        assertEquals(listOf("Gauche", "Haut"), table.rows[0].indices.map { cellText(table, 0, it) })
        assertEquals(listOf("", "Bas"), table.rows[1].indices.map { cellText(table, 1, it) })
    }

    @Test
    fun javascriptLinkIsDropped() {
        val runs = paragraphs(RichPaste.fromHtml(PasteFixtures.LINKS)).single().runs
        assertEquals("Clique et ok", runs.joinToString("") { it.text })
        assertNull(runs.first { it.text.startsWith("Clique") }.link)
        assertEquals("https://ok.ch", runs.single { it.text == "ok" }.link)
    }

    @Test
    fun imagesAndStylesAreDropped() {
        val para = paragraphs(RichPaste.fromHtml(PasteFixtures.STYLES_AND_IMAGES)).single()
        assertEquals("surligné", para.text)
        assertNull(para.runs.single().color)
    }

    @Test
    fun pdfTextReflows() {
        val blocks = RichPaste.fromPlainText(PasteFixtures.PDF_TEXT)
        assertEquals(5, blocks.size)
        assertEquals("Avantages bénévoles 2027", blocks[0].text)
        assertTrue(blocks[1].text.startsWith("Chaque bénévole"))
        assertTrue("gratuite pour toutes" in blocks[1].text)
        assertTrue(blocks[1].text.endsWith("sans alcool."))
        assertTrue(blocks[2].text.startsWith("Les rangs") && blocks[2].text.endsWith("saison."))
        assertEquals(listOf(InfoList.BULLET, InfoList.BULLET), blocks.drop(3).map { it.list })
        assertEquals(listOf("Entrée gratuite avec une personne invitée", "Rabais au bar"), blocks.drop(3).map { it.text })
    }

    @Test
    fun hyphenatedWordIsJoined() {
        val text = "Les personnes qui donnent un coup de main à la soirée reçoivent un rabais béné-\n" +
            "vole sur toutes les boissons servies au bar jusqu'à la fermeture de la salle."
        assertEquals(1, RichPaste.fromPlainText(text).size)
        assertTrue("rabais bénévole sur" in RichPaste.fromPlainText(text)[0].text)
    }

    @Test
    fun plainShortLinesStayLines() {
        val blocks = RichPaste.fromPlainText("Lundi: bar\nMardi: vestiaire\n1. Arriver tôt")
        assertEquals(listOf("Lundi: bar", "Mardi: vestiaire", "Arriver tôt"), blocks.map { it.text })
        assertEquals(InfoList.NUMBER, blocks[2].list)
    }

    @Test
    fun greyAndBlackBecomeDefault() {
        assertNull(RichColors.normalize("rgb(51,51,51)"))
        assertNull(RichColors.normalize("#000000"))
        assertNull(RichColors.normalize("black"))
        assertNull(RichColors.normalize("#fff"))
        assertNull(RichColors.normalize("windowtext"))
        assertNull(RichColors.normalize("rgba(211, 61, 27, 0.2)"))
        assertEquals("#d33d1b", RichColors.normalize("#D33D1B"))
        assertEquals("#d33d1b", RichColors.normalize("rgba(211, 61, 27, 1.0)"))
        assertEquals("#ff0000", RichColors.normalize("red"))
    }

    @Test
    fun longPlainLinesStayParagraphs() {
        val line = "Chaque bénévole qui fait un shift reçoit une entrée gratuite pour la soirée de son choix, valable toute la saison, et un rabais sur les boissons au bar."
        val text = listOf(line, line.replace("Chaque", "Tout"), line.replace("Chaque", "Un")).joinToString("\n")
        assertEquals(3, RichPaste.fromPlainText(text).size)
    }
}
