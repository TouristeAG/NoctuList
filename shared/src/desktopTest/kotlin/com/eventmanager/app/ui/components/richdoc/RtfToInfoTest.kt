package com.eventmanager.app.ui.components.richdoc

import com.eventmanager.app.portal.info.InfoAlign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RtfToInfoTest {
    private val rtf =
        """{\rtf1\ansi{\fonttbl\f0 Helvetica;}{\colortbl;\red211\green61\blue27;}""" +
            """\qc\fs48\b Titre\b0\fs24\par\ql\i texte\i0  \cf1 orange\cf0  et \ul soulign\'e9\ulnone\par}"""

    @Test
    fun rtfBoldItalicSizeAndAlignment() {
        val blocks = RtfToInfo.convert(rtf)
        assertEquals(2, blocks.size, blocks.toString())
        val title = blocks[0]
        assertEquals(InfoAlign.C, title.align)
        assertEquals("Titre", title.text)
        assertTrue(title.runs.single().b)
        assertEquals(32, title.runs.single().size)

        val body = blocks[1]
        assertEquals(InfoAlign.L, body.align)
        assertEquals("texte orange et souligné", body.text)
        val italic = body.runs.first { it.text.contains("texte") }
        assertTrue(italic.i)
        assertEquals(null, italic.size)
        assertEquals("#d33d1b", body.runs.first { it.text.contains("orange") }.color)
        assertTrue(body.runs.first { it.text.contains("souligné") }.u)
    }

    @Test
    fun clipContentPrefersHtmlThenRtfThenText() {
        val html = ClipContent(html = "<p><b>Gras</b></p>", rtf = rtf, text = "Gras")
        assertTrue(html.toBlocks(RtfToInfo::convert).single().runs.single().b)
        val rtfOnly = ClipContent(rtf = rtf, text = "Titre")
        assertEquals(2, rtfOnly.toBlocks(RtfToInfo::convert).size)
        val textOnly = ClipContent(rtf = rtf, text = "Titre")
        assertEquals(listOf("Titre"), textOnly.toBlocks(null).map { it.text })
    }
}
