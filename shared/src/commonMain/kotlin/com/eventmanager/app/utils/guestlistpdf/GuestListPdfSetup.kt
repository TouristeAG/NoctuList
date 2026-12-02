package com.eventmanager.app.utils.guestlistpdf

import com.eventmanager.app.data.guestlist.GuestListExternalPerson
import com.eventmanager.app.data.guestlist.GuestListExternalType
import com.eventmanager.app.data.guestlist.GuestListPdfPrefs
import com.eventmanager.app.data.guestlist.GuestListSelection
import com.eventmanager.app.data.models.VolunteerRank
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * English PDF labels, used when the font cannot draw one of the app language labels.
 * Kept in code on purpose: loading another locale's compose resources at runtime is not
 * supported. Must stay equal to the guest_list_pdf_label_* keys of values/strings.xml
 * (checked by GuestListPdfSetupTest).
 */
val GuestListPdfEnglishLabels = GuestListPdfLabels(
    heading = "Guestlist",
    colName = "Name",
    colType = "Type",
    colPlusOnes = "+1",
    colValidity = "Validity",
    colRemarks = "Remarks",
    volunteer = "Volunteer",
    guest = "Guest",
    listPrefix = "List · %s",
    onlyDay = "Only %s",
    untilDay = "Until %s",
    fromDay = "From %s",
    entriesLeftOne = "1 entry left",
    entriesLeftMany = "%d entries left",
    nobodyOnList = "Nobody on the list",
    onList = "%s on the list",
    onListBreakdown = "%1${'$'}s on the list: %2${'$'}s and %3${'$'}s",
    people = "%d people",
    peopleOne = "1 person",
    companionsOne = "1 possible companion",
    companionsMany = "%d possible companions",
    maxEntries = "%1${'$'}s, so %2${'$'}d entries at most",
    plusOnesInline = "(+%d)",
    volunteers = "%d volunteers",
    volunteersOne = "1 volunteer",
    guests = "%d guests",
    guestsOne = "1 guest",
    generatedOn = "Generated on %s",
    periodRange = "From %s to %s",
    sectionVolunteers = "Volunteers",
    sectionPermanent = "Permanent guests",
    sectionTemporary = "Temporary lists",
    sectionExternal = "Added by hand",
    legendVolunteer = "Volunteer",
    legendTemporary = "Temporary list",
    legendExternal = "Added by hand",
    entriesShort = "%d ent.",
    shortUntil = "to %s",
    shortFrom = "from %s",
)

val GuestListPdfEnglishLocale: Locale = Locale("en", "GB")

/** Turns the screen state and the saved settings into builder and layout inputs. Pure. */
object GuestListPdfSetup {
    private val ZONE: ZoneId = ZoneId.of("Europe/Zurich")
    private val FILE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    /** Ranks offered in the screen. ETOILE is never offered: the builder files it with NOVA. */
    val offeredRanks: List<VolunteerRank> = listOf(
        VolunteerRank.NOVA,
        VolunteerRank.GALAXIE,
        VolunteerRank.ORION,
        VolunteerRank.VETERAN,
        VolunteerRank.SPECIAL,
    )

    /** The evening "now" belongs to, with the app day change offset. */
    fun effectiveDay(nowMillis: Long, offsetHours: Int, zone: ZoneId = ZONE): LocalDate =
        Instant.ofEpochMilli(nowMillis).atZone(zone).minusHours(offsetHours.toLong()).toLocalDate()

    fun selectedRanks(prefs: GuestListPdfPrefs): Set<VolunteerRank> =
        offeredRanks.filter { it.name in prefs.ranks }.toSet()

    fun selection(
        prefs: GuestListPdfPrefs,
        startDay: LocalDate,
        endDay: LocalDate,
        excludedIds: Set<String>,
    ): GuestListSelection {
        val (first, last) = days(prefs, startDay, endDay)
        return GuestListSelection(
            startDay = first,
            endDay = last,
            venueName = prefs.venueName.trim().ifEmpty { null },
            includeTemporary = prefs.includeTemporary,
            includePermanent = prefs.includePermanent,
            includeVolunteers = prefs.includeVolunteers,
            ranks = selectedRanks(prefs),
            includeUniqueEntries = prefs.includeUniqueEntries,
            includePartial = prefs.includePartial,
            externals = prefs.externals,
            excludedIds = excludedIds,
        )
    }

    fun options(
        prefs: GuestListPdfPrefs,
        title: String,
        venueLabel: String,
        startDay: LocalDate,
        endDay: LocalDate,
        nowMillis: Long,
        locale: Locale,
        logos: List<PdfLogo> = emptyList(),
    ): GuestListPdfOptions {
        val (first, last) = days(prefs, startDay, endDay)
        return GuestListPdfOptions(
            title = title.trim(),
            venueLabel = venueLabel,
            startDay = first,
            endDay = last,
            generatedAtMillis = nowMillis,
            grouping = grouping(prefs),
            compact = prefs.compact,
            checkboxes = prefs.checkboxes,
            blankLines = prefs.blankLines,
            topography = prefs.topography,
            palette = GuestListPdfThemes.palette(prefs.themeId, prefs.customThemes),
            showUniqueCount = prefs.showUniqueCount,
            locale = locale,
            logos = logos,
            columns = prefs.columns.coerceIn(1, 3),
            showType = prefs.showType,
        )
    }

    /** Association logo then second logo, each only when its setting is on and the image is readable. */
    fun logos(prefs: GuestListPdfPrefs, association: PdfLogo?, partner: PdfLogo?): List<PdfLogo> =
        listOfNotNull(association.takeIf { prefs.showLogo }, partner.takeIf { prefs.showPartnerLogo })

    /** A logo the PDF can draw, or null when the bytes are missing or not a readable image. */
    fun readableLogo(png: ByteArray?, imageSize: (ByteArray) -> PdfImageSize?): PdfLogo? {
        if (png == null || png.isEmpty()) return null
        return imageSize(png)?.let { PdfLogo(png, it) }
    }

    /** The selected theme: a built-in base, a custom theme, or the light base when the id is unknown. */
    fun selectedTheme(prefs: GuestListPdfPrefs): GuestListPdfTheme = when (prefs.themeId) {
        GuestListPdfThemes.DARK_ID -> GuestListPdfThemes.darkBase
        GuestListPdfThemes.LIGHT_ID -> GuestListPdfThemes.lightBase
        else -> prefs.customThemes.firstOrNull { it.id == prefs.themeId } ?: GuestListPdfThemes.lightBase
    }

    /** Copies the selected theme under [name] and selects the copy; unchanged once 20 custom themes exist. */
    fun addTheme(prefs: GuestListPdfPrefs, newId: String, name: String): GuestListPdfPrefs {
        if (prefs.customThemes.size >= GuestListPdfThemes.MAX_CUSTOM_THEMES) return prefs
        if (GuestListPdfThemes.isBuiltIn(newId) || prefs.customThemes.any { it.id == newId }) return prefs
        val copy = GuestListPdfThemes.copyOf(selectedTheme(prefs), newId, name)
        return prefs.copy(themeId = newId, customThemes = prefs.customThemes + copy)
    }

    /** Replaces the custom theme with the same id; built-in themes are not editable. */
    fun updateTheme(prefs: GuestListPdfPrefs, theme: GuestListPdfTheme): GuestListPdfPrefs =
        prefs.copy(customThemes = prefs.customThemes.map { if (it.id == theme.id) theme else it })

    /** Removes a custom theme; when it was selected the light theme is selected again. */
    fun deleteTheme(prefs: GuestListPdfPrefs, themeId: String): GuestListPdfPrefs {
        if (prefs.customThemes.none { it.id == themeId }) return prefs
        return prefs.copy(
            themeId = if (prefs.themeId == themeId) GuestListPdfThemes.LIGHT_ID else prefs.themeId,
            customThemes = prefs.customThemes.filter { it.id != themeId },
        )
    }

    /** The saved grouping; A-Z when the type is hidden (section titles would show it), the saved value is kept. */
    fun grouping(prefs: GuestListPdfPrefs): GuestListGrouping =
        if (!prefs.showType) GuestListGrouping.ALPHABETICAL
        else GuestListGrouping.entries.firstOrNull { it.name == prefs.grouping } ?: GuestListGrouping.ALPHABETICAL

    /** "guestlist_yyyyMMdd_HHmmss.pdf", Zurich time. */
    fun fileName(nowMillis: Long, zone: ZoneId = ZONE): String =
        "guestlist_${FILE_STAMP.format(Instant.ofEpochMilli(nowMillis).atZone(zone))}.pdf"

    /** Custom types already typed for people added by hand, for suggestions. */
    fun customTypeSuggestions(externals: List<GuestListExternalPerson>): List<String> =
        externals.asSequence()
            .filter { it.type == GuestListExternalType.CUSTOM }
            .map { it.customType.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
            .toList()

    /**
     * App language labels when the PDF font can draw every one of them, otherwise the English
     * labels with an English locale (day names are written in that locale too).
     */
    fun resolveLabels(
        localized: GuestListPdfLabels,
        localizedLocale: Locale,
        canDisplay: (String) -> Boolean,
    ): Pair<GuestListPdfLabels, Locale> =
        if (allTexts(localized).all(canDisplay)) localized to localizedLocale
        else GuestListPdfEnglishLabels to GuestListPdfEnglishLocale

    fun allTexts(labels: GuestListPdfLabels): List<String> = with(labels) {
        listOf(
            heading, colName, colType, colPlusOnes, colValidity, colRemarks, volunteer, guest,
            listPrefix, onlyDay, untilDay, fromDay, entriesLeftOne, entriesLeftMany,
            nobodyOnList, onList, onListBreakdown, people, peopleOne, companionsOne, companionsMany,
            maxEntries, plusOnesInline, volunteers, volunteersOne, guests, guestsOne, generatedOn, periodRange,
            sectionVolunteers, sectionPermanent, sectionTemporary, sectionExternal,
            legendVolunteer, legendTemporary, legendExternal, entriesShort, shortUntil, shortFrom,
        )
    }

    /** "Densité" only changes the 1-column table: shown only then; the saved value is kept. */
    fun showsDensity(prefs: GuestListPdfPrefs): Boolean = prefs.columns == 1

    /** "Par type" would show the type through the section titles: shown only with the type. */
    fun showsGrouping(prefs: GuestListPdfPrefs): Boolean = prefs.showType

    /** The preview page to show: [current] kept within the pages, 0 when there are none. */
    fun previewPageIndex(current: Int, pageCount: Int): Int =
        if (pageCount <= 0) 0 else current.coerceIn(0, pageCount - 1)

    /** One evening uses the start day only; a period is put in order. */
    private fun days(prefs: GuestListPdfPrefs, startDay: LocalDate, endDay: LocalDate): Pair<LocalDate, LocalDate> =
        if (!prefs.periodMode) startDay to startDay
        else minOf(startDay, endDay) to maxOf(startDay, endDay)
}
