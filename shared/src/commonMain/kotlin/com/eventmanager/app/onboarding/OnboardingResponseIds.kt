package com.eventmanager.app.onboarding

import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest

/**
 * Whitespace for identifiers: every char up to U+0020, U+00A0 and U+FEFF. Kotlin and JavaScript disagree
 * on other characters, so the id rules (and their server port) trim and test blankness with this set only.
 * Text is hashed as given: no Unicode normalisation.
 */
private fun isIdSpace(c: Char): Boolean = c <= ' ' || c == '\u00A0' || c == '\uFEFF'

internal fun idTrim(text: String): String = text.trim(::isIdSpace)

internal fun idBlank(text: String): Boolean = text.all(::isIdSpace)

internal fun sha256Hex(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

fun responseDocId(kind: OnboardingSourceKind, sourceId: String, responseId: String): String =
    "r_" + sha256Hex("${kind.name}|$sourceId|$responseId").take(24)

fun questionFieldId(key: String): String = "q_" + sha256Hex(key).take(12)

private val TIMESTAMP = Regex("""^\d{1,4}[./-]\d{1,2}[./-]\d{1,4}[ T,]+\d{1,2}:\d{2}""")

fun isTimestamp(text: String): Boolean = TIMESTAMP.containsMatchIn(idTrim(text))

fun rowHash(cells: List<String>): String {
    val trimmed = cells.map { idTrim(it) }.dropLastWhile { it.isEmpty() }
    return sha256Hex(trimmed.joinToString("\u001F"))
}

/**
 * One id per data row, "" for a row with no non-blank cell. A row whose trimmed first cell is a timestamp
 * takes that cell as id; if the id was already issued in this table it takes "$first#n" with the smallest
 * n >= 2 not yet issued (so a real cell "t#2" can never be taken twice). Any other row takes [rowHash]:
 * identical rows stay one response.
 */
fun tableResponseIds(dataRows: List<List<String>>): List<String> = issueIds(dataRows) { _, _ -> null }

/**
 * Google Sheets ids, independent of the sheet's locale and of column A's display format. [serials] holds, per data
 * row, column A read with `valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=SERIAL_NUMBER`, as the text of
 * the JSON number Google sent (null when that cell is not a JSON number, or past the end of the list).
 * A non-blank row whose serial is a number in [0, 10^7) AND whose formatted first cell passes [isTimestamp] has the
 * base id `"t" + round(serial × 86400)`: the product is computed exactly on the decimal text (no binary floating
 * point), rounded half up (ties away from zero) to whole seconds and written as plain decimal digits.
 * Every other row follows [tableResponseIds]: a timestamp text, else [rowHash]; a blank row is "".
 * One issued set for the whole sheet, in sheet order: a repeated base id takes "#2", "#3"... as in [tableResponseIds].
 */
fun sheetResponseIds(rows: List<List<String>>, serials: List<String?>): List<String> =
    issueIds(rows) { row, r ->
        val seconds = serials.getOrNull(r)?.let(::serialSeconds)
        if (seconds != null && isTimestamp(row.firstOrNull().orEmpty())) "t$seconds" else null
    }

private val SERIAL_MAX = BigDecimal("10000000")
private val SECONDS_PER_DAY = BigDecimal(86400)

/** Whole seconds of a serial date-time given as decimal text, null when it is not a number in [0, 10^7). */
private fun serialSeconds(text: String): String? {
    val serial = try {
        BigDecimal(text.trim())
    } catch (e: NumberFormatException) {
        return null
    }
    if (serial.signum() < 0 || serial >= SERIAL_MAX) return null
    return serial.multiply(SECONDS_PER_DAY).setScale(0, RoundingMode.HALF_UP).toPlainString()
}

/** [base] gives a row's id before de-duplication, or null for the text rule (timestamp text, else [rowHash]). */
private inline fun issueIds(rows: List<List<String>>, base: (List<String>, Int) -> String?): List<String> {
    val issued = mutableSetOf<String>()
    return rows.mapIndexed { r, row ->
        if (row.all { idBlank(it) }) return@mapIndexed ""
        val first = idTrim(row.firstOrNull().orEmpty())
        val start = base(row, r) ?: if (isTimestamp(first)) first else null
        val id = if (start != null) {
            var candidate = start
            var n = 2
            while (candidate in issued) candidate = "$start#${n++}"
            candidate
        } else {
            rowHash(row)
        }
        issued.add(id)
        id
    }
}

/** False only when there are rows and none starts with a timestamp: the settings then warn. */
fun tableIsTimestamped(dataRows: List<List<String>>): Boolean =
    dataRows.isEmpty() || dataRows.any { isTimestamp(it.firstOrNull().orEmpty()) }
