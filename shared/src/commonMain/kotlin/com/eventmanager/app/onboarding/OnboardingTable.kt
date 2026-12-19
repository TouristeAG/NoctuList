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

/** The first [limit] bytes of [input], or all of it when shorter: a picked CSV file is read up to [CSV_MAX_BYTES] + 1. */
fun readAtMost(input: java.io.InputStream, limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val n = input.read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

sealed interface CsvRead {
    data class Ok(val rows: List<List<String>>) : CsvRead

    /** [code]: TOO_BIG, UNREADABLE or EMPTY. */
    data class Failed(val code: String) : CsvRead
}

/**
 * Reads a CSV file. Over [CSV_MAX_BYTES] is TOO_BIG (nothing is decoded). A UTF-16 BOM means Excel's "Unicode
 * text" export, decoded as UTF-16; otherwise a NUL byte is UNREADABLE, a UTF-8 BOM is dropped, and bytes that are
 * not valid UTF-8 are read as Windows-1252 (Excel in French). A quote that is never closed is UNREADABLE. Rows with
 * no non-blank cell are dropped; no row left is EMPTY.
 */
fun parseCsv(bytes: ByteArray): CsvRead {
    if (bytes.size > CSV_MAX_BYTES) return CsvRead.Failed("TOO_BIG")
    val b0 = bytes.getOrNull(0)?.toInt()?.and(0xff)
    val b1 = bytes.getOrNull(1)?.toInt()?.and(0xff)
    val text = if (b0 == 0xFF && b1 == 0xFE) {
        String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    } else if (b0 == 0xFE && b1 == 0xFF) {
        String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    } else {
        if (bytes.any { it == 0.toByte() }) return CsvRead.Failed("UNREADABLE")
        val start = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) 3 else 0
        try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, start, bytes.size - start)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, start, bytes.size - start, charset("windows-1252"))
        }
    }
    val separator = detectSeparatorOf(text)
    val read = readRows(text, separator) ?: return CsvRead.Failed("UNREADABLE")
    val rows = read.filter { row -> row.any { !idBlank(it) } }
    return if (rows.isEmpty()) CsvRead.Failed("EMPTY") else CsvRead.Ok(rows)
}

private fun isSeparatorChar(c: Char) = c == ',' || c == ';' || c == '\t'

/**
 * The first [limit] logical lines (a line break inside quotes does not end one). A quote opens a quoted cell only
 * at the start of a cell, as in [readRows], so an inch mark in a word is plain text.
 */
private fun logicalLines(text: String, limit: Int): List<String> {
    val lines = ArrayList<String>()
    var quoted = false
    var cellStart = true
    var from = 0
    var i = 0
    while (i < text.length && lines.size < limit) {
        val c = text[i]
        if (quoted) {
            if (c == '"') {
                if (i + 1 < text.length && text[i + 1] == '"') i++ else quoted = false
            }
        } else if (c == '"' && cellStart) {
            quoted = true
            cellStart = false
        } else if (c == '\n' || c == '\r') {
            lines.add(text.substring(from, i))
            if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
            from = i + 1
            cellStart = true
        } else {
            cellStart = isSeparatorChar(c)
        }
        i++
    }
    if (lines.size < limit && from < text.length) lines.add(text.substring(from))
    return lines
}

/** Counts of `,` `;` tab outside quotes, in that order. */
private fun separatorCounts(line: String): IntArray {
    val counts = IntArray(3)
    var quoted = false
    var cellStart = true
    var i = 0
    while (i < line.length) {
        val c = line[i]
        if (quoted) {
            if (c == '"') {
                if (i + 1 < line.length && line[i + 1] == '"') i++ else quoted = false
            }
        } else if (c == '"' && cellStart) {
            quoted = true
            cellStart = false
        } else {
            when (c) {
                ',' -> counts[0]++
                ';' -> counts[1]++
                '\t' -> counts[2]++
            }
            cellStart = isSeparatorChar(c)
        }
        i++
    }
    return counts
}

private val SEPARATORS = charArrayOf(',', ';', '\t')

/**
 * By consistency: the separator whose count outside quotes is at least 1 and the same on the header and on the next
 * non-blank lines (up to 5). Several qualify: the highest count, a tie goes to `;` when the lines hold one, else
 * `,` then tab. None qualifies: [detectSeparator] on the first line.
 */
private fun detectSeparatorOf(text: String): Char {
    val lines = logicalLines(text, 40).filter { !idBlank(it) }.take(6)
    if (lines.isEmpty()) return ','
    val counts = lines.map(::separatorCounts)
    val qualifying = (0..2).filter { k -> counts[0][k] >= 1 && counts.all { it[k] == counts[0][k] } }
    if (qualifying.isEmpty()) return detectSeparator(lines[0])
    val best = qualifying.maxOf { counts[0][it] }
    val top = qualifying.filter { counts[0][it] == best }
    if (top.size > 1 && 1 in top) return ';'
    return SEPARATORS[top.first()]
}

/** The most frequent of `,` `;` tab outside quotes; a tie goes to `,` then `;`. */
fun detectSeparator(firstLine: String): Char {
    val c = separatorCounts(firstLine)
    return when {
        c[0] >= c[1] && c[0] >= c[2] -> ','
        c[1] >= c[2] -> ';'
        else -> '\t'
    }
}

/** Null when the text ends inside an unclosed quote. */
private fun readRows(text: String, separator: Char): List<List<String>>? {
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
    if (quoted) return null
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

private val WITH_SECONDS = Regex("""\d{1,2}:\d{2}:\d{2}""")

/** CSV only: a first cell that is a timestamp without seconds (Excel re-saves drop them). */
private fun isMinuteTimestamp(row: List<String>): Boolean {
    val first = idTrim(row.firstOrNull().orEmpty())
    return isTimestamp(first) && !WITH_SECONDS.containsMatchIn(first)
}

/**
 * First row = questions, null when there is no row. Column 1 is not a question (nor an answer) when there are data
 * rows and the table is timestamped, or when its header is a known timestamp header. A blank header is `col_n`
 * (n: 1-based position of the column), a repeated one gets ` (2)`, ` (3)`; a column with a blank header and only
 * blank cells (Excel's trailing separator) is dropped. At most [OnboardingLimits.FIELDS] question columns; a label is
 * cut to [OnboardingLimits.QUESTION_LABEL], the key is not. A blank or missing cell gives no answer. A row with
 * nothing in it, or that repeats the header (two exports pasted together), has id "" and is skipped. The cursor is
 * `{data rows}:{id of the last data row}`.
 *
 * For [OnboardingSourceKind.CSV] only, a row whose first cell is a timestamp without seconds takes [rowHash] as id:
 * all CSV files share the empty source id, so two files with the same minute would otherwise collide.
 *
 * [serials] (Google Sheets only): column A of each data row unformatted, see [sheetResponseIds]; ids then follow
 * that rule. Null keeps the rule above.
 */
fun tableBatch(
    kind: OnboardingSourceKind,
    sourceId: String,
    title: String,
    rows: List<List<String>>,
    zone: ZoneId,
    serials: List<String?>? = null,
): ImportBatch? {
    if (rows.isEmpty()) return null
    val header = rows[0]
    val data = rows.drop(1)
    val timestamped = tableIsTimestamped(data)
    val firstIsTime = (data.isNotEmpty() && timestamped) ||
        (header.isNotEmpty() && fold(idTrim(header[0])) in TIMESTAMP_HEADERS)
    val skip = if (firstIsTime) 1 else 0

    val trimmedHeader = header.map { idTrim(it) }.dropLastWhile { it.isEmpty() }
    val repeatsHeader = data.map { row -> row.map { idTrim(it) }.dropLastWhile { it.isEmpty() } == trimmedHeader && trimmedHeader.isNotEmpty() }
    val usable = data.mapIndexed { r, row -> if (repeatsHeader[r]) emptyList() else row }

    val used = HashSet<String>()
    val columns = ArrayList<Pair<Int, String>>()
    for (index in skip until header.size) {
        if (columns.size >= OnboardingLimits.FIELDS) break
        val trimmed = idTrim(header[index])
        if (trimmed.isEmpty() && usable.all { idBlank(it.getOrNull(index).orEmpty()) }) continue
        val base = if (trimmed.isEmpty()) "col_${index + 1}" else trimmed
        var key = base
        var n = 2
        while (!used.add(key)) key = "$base (${n++})"
        columns.add(index to key)
    }

    val ids = if (serials != null) sheetResponseIds(usable, serials) else responseIds(kind, usable)
    val responses = usable.indices.mapNotNull { r ->
        val id = ids[r]
        if (id.isEmpty()) return@mapNotNull null
        val row = usable[r]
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
        questions = columns.map { OnboardingQuestion(it.second, it.second.take(OnboardingLimits.QUESTION_LABEL)) },
        responses = responses,
        cursor = "${data.size}:${ids.lastOrNull().orEmpty()}",
        timestamped = timestamped,
    )
}

private fun responseIds(kind: OnboardingSourceKind, rows: List<List<String>>): List<String> {
    if (kind != OnboardingSourceKind.CSV) return tableResponseIds(rows)
    val minute = rows.map { row -> row.any { !idBlank(it) } && isMinuteTimestamp(row) }
    val others = tableResponseIds(rows.filterIndexed { i, _ -> !minute[i] }).iterator()
    return rows.mapIndexed { i, row -> if (minute[i]) rowHash(row) else others.next() }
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
        // The deterministic id, or the next free one when another column already holds it: never two columns in one field.
        var id = questionFieldId(key)
        var n = 2
        while (id in taken) id = questionFieldId("$key ($n)").also { n++ }
        if (result.none { it.id == id } && result.size < OnboardingLimits.FIELDS) {
            result.add(OnboardingField(id, cleanName(label.ifBlank { key }), OnboardingTarget.CUSTOM, false, true, ""))
        }
        take(key, id)
    }
    return CsvMapping(result, mapping)
}
