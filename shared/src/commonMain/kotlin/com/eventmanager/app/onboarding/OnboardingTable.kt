package com.eventmanager.app.onboarding

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

const val CSV_MAX_BYTES = 5 * 1024 * 1024

sealed interface CsvRead {
    data class Ok(val rows: List<List<String>>) : CsvRead

    /** [code]: TOO_BIG, UNREADABLE or EMPTY. */
    data class Failed(val code: String) : CsvRead
}

/**
 * Reads a CSV file. Over [CSV_MAX_BYTES] is TOO_BIG (nothing is decoded), a NUL byte is UNREADABLE, a UTF-8
 * BOM is dropped, bytes that are not valid UTF-8 are read as Windows-1252 (Excel in French). Rows with no
 * non-blank cell are dropped; no row left is EMPTY.
 */
fun parseCsv(bytes: ByteArray): CsvRead {
    if (bytes.size > CSV_MAX_BYTES) return CsvRead.Failed("TOO_BIG")
    if (bytes.any { it == 0.toByte() }) return CsvRead.Failed("UNREADABLE")
    val start = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) 3 else 0
    val buffer = ByteBuffer.wrap(bytes, start, bytes.size - start)
    val text = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(buffer).toString()
    } catch (e: CharacterCodingException) {
        String(bytes, start, bytes.size - start, charset("windows-1252"))
    }
    val separator = detectSeparator(firstLineOf(text))
    val rows = readRows(text, separator).filter { row -> row.any { !idBlank(it) } }
    return if (rows.isEmpty()) CsvRead.Failed("EMPTY") else CsvRead.Ok(rows)
}

/** The text up to the first line break that is not inside quotes. */
private fun firstLineOf(text: String): String {
    var quoted = false
    for (i in text.indices) {
        val c = text[i]
        if (c == '"') quoted = !quoted
        else if (!quoted && (c == '\n' || c == '\r')) return text.substring(0, i)
    }
    return text
}

/** The most frequent of `,` `;` tab outside quotes; a tie goes to `,` then `;`. */
fun detectSeparator(firstLine: String): Char {
    var comma = 0
    var semicolon = 0
    var tab = 0
    var quoted = false
    for (c in firstLine) {
        when {
            c == '"' -> quoted = !quoted
            quoted -> Unit
            c == ',' -> comma++
            c == ';' -> semicolon++
            c == '\t' -> tab++
        }
    }
    return when {
        comma >= semicolon && comma >= tab -> ','
        semicolon >= tab -> ';'
        else -> '\t'
    }
}

private fun readRows(text: String, separator: Char): List<List<String>> {
    val rows = ArrayList<List<String>>()
    var row = ArrayList<String>()
    val cell = StringBuilder()
    var quoted = false
    var cellStarted = false
    var i = 0
    fun endCell() {
        row.add(cell.toString())
        cell.setLength(0)
        cellStarted = false
    }
    fun endRow() {
        endCell()
        rows.add(row)
        row = ArrayList()
    }
    while (i < text.length) {
        val c = text[i]
        if (quoted) {
            if (c == '"') {
                if (i + 1 < text.length && text[i + 1] == '"') {
                    cell.append('"')
                    i++
                } else {
                    quoted = false
                }
            } else {
                cell.append(c)
            }
        } else {
            when {
                c == '"' && !cellStarted -> {
                    quoted = true
                    cellStarted = true
                }
                c == separator -> endCell()
                c == '\r' -> {
                    if (i + 1 < text.length && text[i + 1] == '\n') i++
                    endRow()
                }
                c == '\n' -> endRow()
                else -> {
                    cell.append(c)
                    cellStarted = true
                }
            }
        }
        i++
    }
    if (cellStarted || cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

private val ISO_TIME = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})[T ](\d{1,2}):(\d{2})(?::(\d{2}))?(?:\.\d+)?\s*(Z|[+-]\d{2}(?::?\d{2})?)?$""")
private val LOCAL_TIME = Regex("""^(\d{1,2})[./-](\d{1,2})[./-](\d{4})[ T,]+(\d{1,2}):(\d{2})(?::(\d{2}))?$""")

/**
 * ISO forms and `d/M/yyyy H:mm[:ss]` with `/`, `.` or `-`: day first, month first only when the second number is
 * above 12; no zone in the text means [zone]. Null for anything else. For the "received on" line only, never an id.
 */
fun parseTimestamp(text: String, zone: ZoneId): Long? {
    val t = idTrim(text)
    try {
        ISO_TIME.matchEntire(t)?.let { m ->
            val (y, mo, d, h, mi) = m.destructured
            val local = LocalDateTime.of(y.toInt(), mo.toInt(), d.toInt(), h.toInt(), mi.toInt(), m.groupValues[6].ifEmpty { "0" }.toInt())
            val offset = m.groupValues[7]
            return when {
                offset.isEmpty() -> local.atZone(zone).toInstant().toEpochMilli()
                offset == "Z" -> local.toInstant(ZoneOffset.UTC).toEpochMilli()
                else -> {
                    val digits = offset.substring(1).replace(":", "")
                    val hours = digits.substring(0, 2).toInt()
                    val minutes = if (digits.length > 2) digits.substring(2).toInt() else 0
                    val total = (hours * 3600 + minutes * 60) * if (offset[0] == '-') -1 else 1
                    OffsetDateTime.of(local, ZoneOffset.ofTotalSeconds(total)).toInstant().toEpochMilli()
                }
            }
        }
        LOCAL_TIME.matchEntire(t)?.let { m ->
            val first = m.groupValues[1].toInt()
            val second = m.groupValues[2].toInt()
            val (day, month) = if (second > 12) second to first else first to second
            val local = LocalDateTime.of(
                m.groupValues[3].toInt(), month, day, m.groupValues[4].toInt(), m.groupValues[5].toInt(),
                m.groupValues[6].ifEmpty { "0" }.toInt(),
            )
            return local.atZone(zone).toInstant().toEpochMilli()
        }
    } catch (e: DateTimeException) {
        return null
    }
    return null
}

private val TIMESTAMP_HEADERS = setOf(
    "horodateur", "horodatage", "timestamp", "submitted at", "submission date", "marca temporal", "date de soumission",
)

/**
 * First row = questions, null when there is no row. Column 1 is not a question (nor an answer) when there are data
 * rows and the table is timestamped, or when its header is a known timestamp header. A blank header is `col_n`
 * (n: 1-based position of the column), a repeated one gets ` (2)`, ` (3)`. At most [OnboardingLimits.FIELDS]
 * question columns. A blank or missing cell gives no answer. Rows with id "" (nothing in them) are skipped.
 * The cursor is `{data rows}:{id of the last data row}`.
 */
fun tableBatch(
    kind: OnboardingSourceKind,
    sourceId: String,
    title: String,
    rows: List<List<String>>,
    now: Long,
    zone: ZoneId,
): ImportBatch? {
    if (rows.isEmpty()) return null
    val header = rows[0]
    val data = rows.drop(1)
    val timestamped = tableIsTimestamped(data)
    val firstIsTime = (data.isNotEmpty() && timestamped) ||
        (header.isNotEmpty() && fold(idTrim(header[0])) in TIMESTAMP_HEADERS)
    val skip = if (firstIsTime) 1 else 0

    val used = HashSet<String>()
    val columns = ArrayList<Pair<Int, String>>()
    for (index in skip until header.size) {
        if (columns.size >= OnboardingLimits.FIELDS) break
        val trimmed = idTrim(header[index])
        val base = if (trimmed.isEmpty()) "col_${index + 1}" else trimmed
        var key = base
        var n = 2
        while (!used.add(key)) key = "$base (${n++})"
        columns.add(index to key)
    }

    val ids = tableResponseIds(data)
    val responses = data.indices.mapNotNull { r ->
        val id = ids[r]
        if (id.isEmpty()) return@mapNotNull null
        val row = data[r]
        val answers = columns.mapNotNull { (index, key) ->
            val cell = row.getOrNull(index)
            if (cell == null || idBlank(cell)) null else key to cell
        }
        RawResponse(id, row.firstOrNull()?.let { parseTimestamp(it, zone) } ?: 0L, answers)
    }
    return ImportBatch(
        kind = kind,
        sourceId = sourceId,
        title = title,
        questions = columns.map { OnboardingQuestion(it.second, it.second) },
        responses = responses,
        cursor = "${data.size}:${ids.lastOrNull().orEmpty()}",
        timestamped = timestamped,
    )
}

data class CsvMapping(val fields: List<OnboardingField>, val keyToField: Map<String, String>)

/**
 * Matches each CSV column to a field: by source key, else by label (folded), else by the recognised target, else a
 * new field filled by hand (within [OnboardingLimits.FIELDS]; past it the column has no entry). Each rule runs over
 * all columns before the next one starts, and a field goes to one column only.
 */
fun csvMapping(fields: List<OnboardingField>, questions: List<OnboardingQuestion>): CsvMapping {
    val keys = LinkedHashMap<String, String>()
    for (q in questions) {
        val key = idTrim(q.key)
        if (key.isNotEmpty() && key !in keys) keys[key] = q.label
    }
    val result = fields.toMutableList()
    val mapping = LinkedHashMap<String, String>()
    val taken = HashSet<String>()
    fun take(key: String, fieldId: String) {
        mapping[key] = fieldId
        taken.add(fieldId)
    }

    for (key in keys.keys) {
        result.firstOrNull { it.id !in taken && idTrim(it.sourceKey) == key }?.let { take(key, it.id) }
    }
    for ((key, label) in keys) {
        if (key in mapping) continue
        val folded = fold(idTrim(label.ifBlank { key }))
        result.firstOrNull { it.id !in taken && fold(idTrim(it.label)) == folded }?.let { take(key, it.id) }
    }
    for ((key, label) in keys) {
        if (key in mapping) continue
        val target = recogniseTarget(label.ifBlank { key })
        if (target == OnboardingTarget.CUSTOM) continue
        val candidates = result.filter { it.id !in taken && it.target == target }
        (candidates.firstOrNull { it.active } ?: candidates.firstOrNull())?.let { take(key, it.id) }
    }
    for ((key, label) in keys) {
        if (key in mapping) continue
        val id = questionFieldId(key)
        if (id in taken) continue
        if (result.any { it.id == id }) {
            take(key, id)
            continue
        }
        if (result.size >= OnboardingLimits.FIELDS) continue
        result.add(OnboardingField(id, cleanName(label.ifBlank { key }), OnboardingTarget.CUSTOM, false, true, ""))
        take(key, id)
    }
    return CsvMapping(result, mapping)
}
