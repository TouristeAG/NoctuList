package com.eventmanager.app.ui.screens.photobooth

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * The end of a link as the guests and the administrators read it: the weekday with the date ("samedi 12 décembre"),
 * then the time ("23:41"), in [locale]. A link can last a week, so the weekday alone could name the wrong day. The
 * year is written only when it is not the year of [today].
 */
internal fun linkEndParts(
    millis: Long,
    locale: Locale,
    zone: ZoneId,
    today: LocalDate = LocalDate.now(zone),
): Pair<String, String> {
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    val withYear = at.year != today.year
    val day = if (locale.language == "la") {
        latinDay(at.toLocalDate(), withYear)
    } else {
        DateTimeFormatter.ofPattern(dayPattern(locale.language, withYear, at.dayOfMonth == 1), locale).format(at)
    }
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(at)
    return day to time
}

/**
 * Weekday, day and month in the order and with the words each language uses; the year only when asked. French
 * writes the first of the month "1er".
 */
private fun dayPattern(language: String, withYear: Boolean, firstOfMonth: Boolean): String = when (language) {
    "fr" -> (if (firstOfMonth) "EEEE d'er' MMMM" else "EEEE d MMMM") + if (withYear) " y" else ""
    "es" -> if (withYear) "EEEE d 'de' MMMM 'de' y" else "EEEE d 'de' MMMM"
    "hi" -> if (withYear) "EEEE, d MMMM y" else "EEEE, d MMMM"
    "zh" -> if (withYear) "y年M月d日EEEE" else "M月d日EEEE"
    else -> if (withYear) "EEEE d MMMM y" else "EEEE d MMMM"
}

/** Java has no Latin names: the day of the week after its planet, the month in the genitive. */
private fun latinDay(date: LocalDate, withYear: Boolean): String {
    val weekday = LATIN_WEEKDAYS[date.dayOfWeek.value - 1]
    val month = LATIN_MONTHS[date.monthValue - 1]
    return "$weekday, ${date.dayOfMonth} $month" + if (withYear) " ${date.year}" else ""
}

private val LATIN_WEEKDAYS = listOf(
    "Lunae dies", "Martis dies", "Mercurii dies", "Iovis dies", "Veneris dies", "Saturni dies", "Solis dies",
)

private val LATIN_MONTHS = listOf(
    "Ianuarii", "Februarii", "Martii", "Aprilis", "Maii", "Iunii",
    "Iulii", "Augusti", "Septembris", "Octobris", "Novembris", "Decembris",
)
