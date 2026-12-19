package com.eventmanager.app.onboarding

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
fun tableResponseIds(dataRows: List<List<String>>): List<String> {
    val issued = mutableSetOf<String>()
    return dataRows.map { row ->
        if (row.all { idBlank(it) }) return@map ""
        val first = idTrim(row.firstOrNull().orEmpty())
        val id = if (isTimestamp(first)) {
            var candidate = first
            var n = 2
            while (candidate in issued) candidate = "$first#${n++}"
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
