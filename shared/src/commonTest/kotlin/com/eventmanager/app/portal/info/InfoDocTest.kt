package com.eventmanager.app.portal.info

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InfoDocTest {
    private fun p(vararg runs: InfoRun, list: InfoList = InfoList.NONE, align: InfoAlign = InfoAlign.L) =
        InfoBlock(runs = runs.toList(), list = list, align = align)

    @Test
    fun roundTripsParagraphAndTable() {
        val doc = InfoDoc(
            blocks = listOf(
                p(InfoRun("Titre", b = true, size = 28), align = InfoAlign.C),
                p(InfoRun("Lien", link = "https://example.ch", color = "#d33d1b"), list = InfoList.BULLET),
                InfoBlock(
                    t = InfoBlock.TABLE,
                    header = true,
                    widths = listOf(0.5f, 0.5f),
                    rows = listOf(
                        listOf(InfoCell(listOf(p(InfoRun("Rang", b = true)))), InfoCell(listOf(p(InfoRun("Entrée"))))),
                        listOf(InfoCell(listOf(p(InfoRun("Nova", i = true, u = true, s = true)))), InfoCell()),
                    ),
                ),
            ),
        )
        assertEquals(doc, InfoDoc.parse(doc.toJson()))
    }

    @Test
    fun parseRejectsGarbage() {
        assertNull(InfoDoc.parse("{x"))
        assertNull(InfoDoc.parse(""))
    }

    @Test
    fun cleanedDropsBlankEdgesAndMergesRuns() {
        val doc = InfoDoc(
            blocks = listOf(
                p(InfoRun("  ")),
                p(InfoRun("Bon", b = true), InfoRun("jour", b = true), InfoRun(" toi")),
                InfoBlock(t = InfoBlock.TABLE, rows = listOf(listOf(InfoCell(listOf(p(InfoRun(" ")))), InfoCell()))),
                p(),
            ),
        )
        val cleaned = doc.cleaned()
        assertEquals(1, cleaned.blocks.size)
        assertEquals(listOf(InfoRun("Bonjour", b = true), InfoRun(" toi")), cleaned.blocks[0].runs)
    }

    @Test
    fun cleanedKeepsBlankParagraphsBetweenContent() {
        val doc = InfoDoc(blocks = listOf(p(InfoRun("A")), p(), p(InfoRun("B"))))
        assertEquals(3, doc.cleaned().blocks.size)
    }

    @Test
    fun safeLinkFilter() {
        assertNull(InfoLinks.safe("javascript:alert(1)"))
        assertNull(InfoLinks.safe("JavaScript:alert(1)"))
        assertNull(InfoLinks.safe("file:///etc/passwd"))
        assertNull(InfoLinks.safe(""))
        assertNull(InfoLinks.safe(null))
        assertEquals("https://a.ch", InfoLinks.safe(" https://a.ch "))
        assertEquals("http://a.ch/x?y=1", InfoLinks.safe("http://a.ch/x?y=1"))
        assertEquals("mailto:a@b.ch", InfoLinks.safe("mailto:a@b.ch"))
        assertEquals("tel:+41790000000", InfoLinks.safe("tel:+41790000000"))
    }

    @Test
    fun emptyDocIsEmpty() {
        assertTrue(InfoDoc().isEmpty())
        assertTrue(InfoDoc(blocks = listOf(p(InfoRun(" \n")))).isEmpty())
        assertFalse(InfoDoc(blocks = listOf(p(InfoRun("x")))).isEmpty())
    }
}
