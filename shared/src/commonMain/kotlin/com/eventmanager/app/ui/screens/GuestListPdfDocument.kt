package com.eventmanager.app.ui.screens

import com.eventmanager.app.data.guestlist.GuestListPdfBuilder
import com.eventmanager.app.data.guestlist.GuestListPdfPrefs
import com.eventmanager.app.data.guestlist.GuestListTotals
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfEngine
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfLabels
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfLayout
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfSetup
import com.eventmanager.app.utils.guestlistpdf.PdfLogo
import com.eventmanager.app.utils.guestlistpdf.PdfPage
import java.time.LocalDate
import java.util.Locale

/** Screen state the PDF is made from, captured so later edits do not change a running job. */
internal data class GuestListPdfRequest(
    val prefs: GuestListPdfPrefs,
    val title: String,
    val startDay: LocalDate,
    val endDay: LocalDate,
    val excludedIds: Set<String>,
    val labels: GuestListPdfLabels,
    val locale: Locale,
    val logos: List<PdfLogo>,
)

/** The data the list is built from. */
internal data class GuestListPdfSource(
    val guests: List<Guest>,
    val volunteers: List<Volunteer>,
    val jobs: List<Job>,
    val jobTypeConfigs: List<JobTypeConfig>,
    val venueAccesses: List<VenueAccess>,
    val offsetHours: Int,
)

internal class GuestListPdfDocument(val pages: List<PdfPage>, val totals: GuestListTotals)

/**
 * Settings to laid out pages, used by both the preview and the generated file so they cannot differ.
 * Call it with the engine held (one job at a time).
 */
internal fun layoutGuestListPdf(
    request: GuestListPdfRequest,
    source: GuestListPdfSource,
    engine: GuestListPdfEngine,
    nowMillis: Long,
    checkCancelled: () -> Unit = {},
): GuestListPdfDocument {
    val selection = GuestListPdfSetup.selection(request.prefs, request.startDay, request.endDay, request.excludedIds)
    val list = GuestListPdfBuilder.build(
        source.guests, source.volunteers, source.jobs, source.jobTypeConfigs, source.venueAccesses, selection,
        nowMillis = nowMillis, offsetHours = source.offsetHours, applyExclusions = true,
        checkCancelled = checkCancelled,
    )
    val totals = GuestListPdfBuilder.totals(list)
    val (labels, locale) = GuestListPdfSetup.resolveLabels(request.labels, request.locale, engine::canDisplay)
    val options = GuestListPdfSetup.options(
        request.prefs, request.title, request.prefs.venueName.trim(),
        request.startDay, request.endDay, nowMillis, locale, request.logos,
    )
    checkCancelled()
    return GuestListPdfDocument(GuestListPdfLayout.layout(list, totals, options, labels, engine), totals)
}
