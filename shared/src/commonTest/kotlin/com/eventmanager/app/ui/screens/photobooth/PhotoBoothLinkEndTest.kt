package com.eventmanager.app.ui.screens.photobooth

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoBoothLinkEndTest {
    private val zone = ZoneId.of("Europe/Zurich")
    // Saturday 12 December 2026, 23:41: a link of seven days made on the Saturday before.
    private val end = ZonedDateTime.of(2026, 12, 12, 23, 41, 0, 0, zone).toInstant().toEpochMilli()
    private val today = LocalDate.of(2026, 12, 5)

    private fun parts(tag: String, today: LocalDate = this.today) =
        linkEndParts(end, Locale.forLanguageTag(tag), zone, today)

    @Test fun frenchNamesTheWeekdayAndTheDate() = assertEquals("samedi 12 décembre" to "23:41", parts("fr"))

    @Test fun englishNamesTheWeekdayAndTheDate() = assertEquals("Saturday 12 December", parts("en").first)

    @Test fun spanishNamesTheWeekdayAndTheDate() = assertEquals("sábado 12 de diciembre", parts("es").first)

    @Test fun chineseWritesTheDateBeforeTheWeekday() {
        assertEquals("12月12日星期六", parts("zh-CN").first)
        assertEquals("12月12日星期六", parts("zh-TW").first)
    }

    @Test fun latinHasItsOwnNames() = assertEquals("Saturni dies, 12 Decembris", parts("la").first)

    @Test fun anotherYearIsWritten() {
        assertEquals("samedi 12 décembre 2026", parts("fr", today = LocalDate.of(2025, 12, 30)).first)
        assertEquals("Saturni dies, 12 Decembris 2026", parts("la", today = LocalDate.of(2025, 12, 30)).first)
    }

    @Test fun frenchWritesTheFirstOfTheMonthAsAnOrdinal() {
        val first = ZonedDateTime.of(2027, 1, 1, 18, 0, 0, 0, zone).toInstant().toEpochMilli()
        fun day(tag: String, today: LocalDate) = linkEndParts(first, Locale.forLanguageTag(tag), zone, today).first
        assertEquals("vendredi 1er janvier", day("fr", LocalDate.of(2027, 1, 1)))
        assertEquals("vendredi 1er janvier 2027", day("fr", LocalDate.of(2026, 12, 28)))
        assertEquals("Friday 1 January", day("en", LocalDate.of(2027, 1, 1)))
        assertEquals("viernes 1 de enero", day("es", LocalDate.of(2027, 1, 1)))
        // The 11th, the 21st and the 31st stay plain numbers.
        val eleventh = ZonedDateTime.of(2027, 1, 11, 18, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("lundi 11 janvier", linkEndParts(eleventh, Locale.FRENCH, zone, LocalDate.of(2027, 1, 1)).first)
    }
}
