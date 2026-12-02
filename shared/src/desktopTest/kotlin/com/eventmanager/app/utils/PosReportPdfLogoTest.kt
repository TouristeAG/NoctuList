package com.eventmanager.app.utils

import com.eventmanager.app.data.reports.PosAccountingReportBuilder
import com.eventmanager.app.data.reports.PosReportPeriod
import com.eventmanager.app.data.reports.PosReportPeriodMode
import com.eventmanager.app.utils.guestlistpdf.pngBytes
import com.lowagie.text.pdf.PdfName
import com.lowagie.text.pdf.PdfReader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PosReportPdfLogoTest {
    private val report = PosAccountingReportBuilder.build(
        transfers = emptyList(),
        salesItems = emptyList(),
        period = PosReportPeriod(
            mode = PosReportPeriodMode.EVENING,
            startMs = 0L,
            endMs = 1L,
            label = "Vendredi",
            closureLabel = null,
            settingsOffsetHours = 6,
            closureHour = 6,
            closureMinute = 0,
        ),
        currencyCode = "CHF",
        generatedAtMs = 1_800_000_000_000L,
    )

    private fun outDir(name: String) = File("build/pos-report-logo-test/$name").apply {
        deleteRecursively()
        mkdirs()
    }

    private fun imageCount(file: File): Int {
        val reader = PdfReader(file.absolutePath)
        val resources = reader.getPageN(1).getAsDict(PdfName.RESOURCES)
        val xObjects = resources.getAsDict(PdfName.XOBJECT) ?: return 0
        return xObjects.keys.count { xObjects.getAsStream(it)?.getAsName(PdfName.SUBTYPE) == PdfName.IMAGE }
    }

    @Test
    fun posReportWithLogoContainsAnImageAndWithoutLogoDoesNot() {
        val withLogo = PosReportPdfRenderer.render(report, outDir("with"), pngBytes(300, 100))
        assertEquals(1, imageCount(withLogo))
        val without = PosReportPdfRenderer.render(report, outDir("without"))
        assertEquals(0, imageCount(without))
    }

    @Test
    fun posReportWithCorruptLogoStillRenders() {
        val file = PosReportPdfRenderer.render(report, outDir("corrupt"), byteArrayOf(1, 2, 3, 4))
        assertTrue(file.exists() && file.length() > 0)
        assertEquals(0, imageCount(file))
    }
}
