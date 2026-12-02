package com.eventmanager.app.utils.guestlistpdf

import com.eventmanager.app.data.guestlist.GuestListExternalPerson
import com.eventmanager.app.data.guestlist.GuestListExternalType
import com.eventmanager.app.data.guestlist.GuestListPdfPrefs
import com.eventmanager.app.data.models.VolunteerRank
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame

class GuestListPdfSetupTest {
    private val zurich = ZoneId.of("Europe/Zurich")
    private val dec1: LocalDate = LocalDate.of(2026, 12, 1)
    private val dec3: LocalDate = LocalDate.of(2026, 12, 3)

    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0, s: Int = 0) =
        ZonedDateTime.of(y, mo, d, h, mi, s, 0, zurich).toInstant().toEpochMilli()

    @Test
    fun etoileIsNeverSelectedEvenIfSaved() {
        val prefs = GuestListPdfPrefs(ranks = setOf("ETOILE", "ORION", "NOVA"))
        val selection = GuestListPdfSetup.selection(prefs, dec1, dec1, emptySet())
        assertEquals(setOf(VolunteerRank.ORION, VolunteerRank.NOVA), selection.ranks)
        assertFalse(VolunteerRank.ETOILE in GuestListPdfSetup.offeredRanks)
    }

    @Test
    fun eveningModeUsesTheStartDayOnly() {
        val selection = GuestListPdfSetup.selection(GuestListPdfPrefs(periodMode = false), dec3, dec1, emptySet())
        assertEquals(dec3, selection.startDay)
        assertEquals(dec3, selection.endDay)
    }

    @Test
    fun periodModePutsDaysInOrder() {
        val prefs = GuestListPdfPrefs(periodMode = true)
        val selection = GuestListPdfSetup.selection(prefs, dec3, dec1, emptySet())
        assertEquals(dec1, selection.startDay)
        assertEquals(dec3, selection.endDay)
        val options = GuestListPdfSetup.options(prefs, "  Soirée  ", "", dec3, dec1, 0L, Locale.FRENCH)
        assertEquals(dec1, options.startDay)
        assertEquals(dec3, options.endDay)
        assertEquals("Soirée", options.title)
    }

    @Test
    fun selectionCarriesSettingsExternalsAndExclusions() {
        val external = GuestListExternalPerson(id = "a", name = "Jeanne")
        val prefs = GuestListPdfPrefs(
            includeTemporary = false, includePermanent = true, includeVolunteers = false,
            includeUniqueEntries = true, includePartial = false, venueName = " Room 58 ",
            externals = listOf(external),
        )
        val selection = GuestListPdfSetup.selection(prefs, dec1, dec1, setOf("g:1"))
        assertEquals("Room 58", selection.venueName)
        assertFalse(selection.includeTemporary)
        assertFalse(selection.includeVolunteers)
        assertEquals(true, selection.includeUniqueEntries)
        assertFalse(selection.includePartial)
        assertEquals(listOf(external), selection.externals)
        assertEquals(setOf("g:1"), selection.excludedIds)
        assertNull(GuestListPdfSetup.selection(GuestListPdfPrefs(venueName = "  "), dec1, dec1, emptySet()).venueName)
    }

    @Test
    fun optionsFollowTheLayoutSettings() {
        val prefs = GuestListPdfPrefs(
            grouping = "BY_TYPE", compact = true, checkboxes = true, blankLines = 20,
            topography = false, dark = true, showUniqueCount = false,
        )
        val options = GuestListPdfSetup.options(prefs, "", "Cave", dec1, dec1, 42L, Locale.FRENCH)
        assertEquals(GuestListGrouping.BY_TYPE, options.grouping)
        assertEquals(true, options.compact)
        assertEquals(true, options.checkboxes)
        assertEquals(20, options.blankLines)
        assertFalse(options.topography)
        assertEquals(true, options.dark)
        assertFalse(options.showUniqueCount)
        assertEquals("Cave", options.venueLabel)
        assertEquals(42L, options.generatedAtMillis)
        assertEquals(GuestListGrouping.ALPHABETICAL, GuestListPdfSetup.grouping(GuestListPdfPrefs(grouping = "??")))
    }

    @Test
    fun effectiveDayAppliesTheOffset() {
        assertEquals(dec1, GuestListPdfSetup.effectiveDay(millis(2026, 12, 2, 3), offsetHours = 6))
        assertEquals(LocalDate.of(2026, 12, 2), GuestListPdfSetup.effectiveDay(millis(2026, 12, 2, 7), offsetHours = 6))
    }

    @Test
    fun fileNameUsesZurichTime() {
        assertEquals("guestlist_20261201_230507.pdf", GuestListPdfSetup.fileName(millis(2026, 12, 1, 23, 5, 7)))
    }

    @Test
    fun customTypeSuggestionsAreDistinctAndSorted() {
        val externals = listOf(
            GuestListExternalPerson(id = "1", name = "a", type = GuestListExternalType.CUSTOM, customType = "Presse"),
            GuestListExternalPerson(id = "2", name = "b", type = GuestListExternalType.CUSTOM, customType = " presse "),
            GuestListExternalPerson(id = "3", name = "c", type = GuestListExternalType.CUSTOM, customType = "Artiste"),
            GuestListExternalPerson(id = "4", name = "d", type = GuestListExternalType.GUEST, customType = "Ignoré"),
            GuestListExternalPerson(id = "5", name = "e", type = GuestListExternalType.CUSTOM, customType = "  "),
        )
        assertEquals(listOf("Artiste", "Presse"), GuestListPdfSetup.customTypeSuggestions(externals))
    }

    @Test
    fun labelsFallBackToEnglishWhenOneCannotBeDrawn() {
        val french = GuestListPdfEnglishLabels.copy(colName = "Nom", sectionExternal = "Ajoutés à la main")
        val (kept, keptLocale) = GuestListPdfSetup.resolveLabels(french, Locale.FRENCH) { true }
        assertSame(french, kept)
        assertEquals(Locale.FRENCH, keptLocale)

        val hindi = french.copy(heading = "गेस्टलिस्ट")
        val (fallback, fallbackLocale) = GuestListPdfSetup.resolveLabels(hindi, Locale("hi")) { text ->
            text.none { it in 'ऀ'..'ॿ' }
        }
        assertEquals(GuestListPdfEnglishLabels, fallback)
        assertEquals(Locale("en", "GB"), fallbackLocale)
    }

    @Test
    fun englishFallbackMatchesValuesStringsXml() {
        val keys = listOf(
            "heading", "col_name", "col_type", "col_plus_ones", "col_validity", "col_remarks", "volunteer", "guest",
            "list_prefix", "only_day", "until_day", "from_day", "entries_left_one", "entries_left_many",
            "nobody_on_list", "on_list", "on_list_breakdown", "people", "people_one", "companions_one", "companions_many",
            "max_entries", "plus_ones_inline", "volunteers", "volunteers_one", "guests", "guests_one", "generated_on", "period_range",
            "section_volunteers", "section_permanent", "section_temporary", "section_external",
        )
        val xml = File("src/commonMain/composeResources/values/strings.xml").readText()
        val fromXml = keys.map { key ->
            Regex("<string name=\"guest_list_pdf_label_$key\">(.*?)</string>").find(xml)?.groupValues?.get(1)
                ?: error("missing guest_list_pdf_label_$key")
        }
        assertEquals(fromXml, GuestListPdfSetup.allTexts(GuestListPdfEnglishLabels))
    }

    @Test
    fun logosFollowSettingsAndSkipUnreadable() {
        val size: (ByteArray) -> PdfImageSize? = { if (it[0] == 1.toByte()) PdfImageSize(10, 10) else null }
        val association = GuestListPdfSetup.readableLogo(byteArrayOf(1), size)
        val partner = GuestListPdfSetup.readableLogo(byteArrayOf(1, 2), size)
        assertNull(GuestListPdfSetup.readableLogo(byteArrayOf(0), size))
        assertNull(GuestListPdfSetup.readableLogo(ByteArray(0), size))
        assertNull(GuestListPdfSetup.readableLogo(null, size))

        fun logos(showLogo: Boolean, showPartner: Boolean, a: PdfLogo? = association, p: PdfLogo? = partner) =
            GuestListPdfSetup.logos(GuestListPdfPrefs(showLogo = showLogo, showPartnerLogo = showPartner), a, p)
        assertEquals(listOf(association!!), logos(showLogo = true, showPartner = false))
        assertEquals(listOf(association, partner!!), logos(showLogo = true, showPartner = true))
        assertEquals(listOf(partner), logos(showLogo = false, showPartner = true))
        assertEquals(listOf(partner), logos(showLogo = true, showPartner = true, a = null))
        assertEquals(emptyList(), logos(showLogo = false, showPartner = false))
    }
}
