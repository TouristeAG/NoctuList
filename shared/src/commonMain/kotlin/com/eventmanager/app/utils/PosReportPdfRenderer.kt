package com.eventmanager.app.utils

import com.eventmanager.app.data.reports.PosAccountingReport
import java.io.File

expect object PosReportPdfRenderer {
    /** [logoPng]: association logo drawn above the title; null or unreadable leaves the report as before. */
    fun render(report: PosAccountingReport, outputDirectory: File, logoPng: ByteArray? = null): File
}

/** POS report logo box: at most 140 x 48 pt, ratio kept. */
internal fun posReportLogoBox(width: Int, height: Int): Pair<Float, Float>? {
    if (width <= 0 || height <= 0) return null
    val scale = minOf(140f / width, 48f / height)
    return width * scale to height * scale
}
