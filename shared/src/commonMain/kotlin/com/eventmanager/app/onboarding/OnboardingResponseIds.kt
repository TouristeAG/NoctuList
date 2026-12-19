package com.eventmanager.app.onboarding

import java.security.MessageDigest

internal fun sha256Hex(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

fun responseDocId(kind: OnboardingSourceKind, sourceId: String, responseId: String): String =
    "r_" + sha256Hex("${kind.name}|$sourceId|$responseId").take(24)

fun questionFieldId(key: String): String = "q_" + sha256Hex(key).take(12)

private val TIMESTAMP = Regex("""^\d{1,4}[./-]\d{1,2}[./-]\d{1,4}[ T,]+\d{1,2}:\d{2}""")

fun isTimestamp(text: String): Boolean = TIMESTAMP.containsMatchIn(text.trim())

fun rowHash(cells: List<String>): String {
    val trimmed = cells.map { it.trim() }.dropLastWhile { it.isEmpty() }
    return sha256Hex(trimmed.joinToString("\u001F"))
}

/** One id per data row, "" for a row with no non-blank cell. */
fun tableResponseIds(dataRows: List<List<String>>): List<String> {
    val seen = mutableMapOf<String, Int>()
    return dataRows.map { row ->
        if (row.all { it.isBlank() }) return@map ""
        val first = row.firstOrNull()?.trim().orEmpty()
        if (isTimestamp(first)) {
            val n = (seen[first] ?: 0) + 1
            seen[first] = n
            if (n == 1) first else "$first#$n"
        } else {
            rowHash(row)
        }
    }
}

/** False only when there are rows and none starts with a timestamp: the settings then warn. */
fun tableIsTimestamped(dataRows: List<List<String>>): Boolean =
    dataRows.isEmpty() || dataRows.any { isTimestamp(it.firstOrNull().orEmpty()) }
