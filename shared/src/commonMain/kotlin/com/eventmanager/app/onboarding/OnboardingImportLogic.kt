package com.eventmanager.app.onboarding

data class RawResponse(val responseId: String, val receivedAt: Long, val answers: List<Pair<String, String>>)

data class ImportBatch(
    val kind: OnboardingSourceKind,
    val sourceId: String,
    val title: String,
    val questions: List<OnboardingQuestion>,
    val responses: List<RawResponse>,
    val cursor: String,
    val timestamped: Boolean = true,
    /** Question key to field id, consulted before the fields' source keys (CSV). */
    val keyToField: Map<String, String> = emptyMap(),
)

private const val MAX_VALUES = 60

/**
 * What is trimmed from an imported answer, on both sides of the import, as an explicit list for a port:
 * U+0000-U+0020, U+00A0, U+1680, U+2000-U+200A, U+2028, U+2029, U+202F, U+205F, U+3000, U+FEFF.
 * [cleanText] is left alone: Part 1 callers keep it.
 */
private fun isAnswerSpace(c: Char): Boolean =
    c <= ' ' || c == '\u00A0' || c == '\u1680' || c in '\u2000'..'\u200A' || c == '\u2028' || c == '\u2029' ||
        c == '\u202F' || c == '\u205F' || c == '\u3000' || c == '\uFEFF'

internal fun cleanAnswer(value: String): String = value.trim(::isAnswerSpace).take(OnboardingLimits.TEXT).trimEnd(::isAnswerSpace)

/**
 * Raw answers to card fields. The field of a key is [keyToField], else the field with that source key,
 * else the deterministic question field id (so an answer without a field yet is kept). An inactive field
 * receives nothing. Values are cleaned with [cleanAnswer], blank ones dropped, two answers to one key joined.
 */
fun answersToFields(
    answers: List<Pair<String, String>>,
    fields: List<OnboardingField>,
    keyToField: Map<String, String> = emptyMap(),
): Map<String, String> {
    val inactive = fields.filter { !it.active }.map { it.id }.toSet()
    val result = LinkedHashMap<String, String>()
    for ((rawKey, rawValue) in answers) {
        val key = idTrim(rawKey)
        if (key.isEmpty()) continue
        val value = cleanAnswer(rawValue)
        if (value.isEmpty()) continue
        val fieldId = keyToField[key]
            ?: fields.firstOrNull { idTrim(it.sourceKey) == key }?.id
            ?: questionFieldId(key)
        if (fieldId in inactive) continue
        val previous = result[fieldId]
        if (previous != null) {
            result[fieldId] = cleanAnswer("$previous, $value")
        } else if (result.size < MAX_VALUES) {
            result[fieldId] = value
        }
    }
    return result
}

fun importOrder(now: Long, index: Int, columnMin: Double?): Double =
    minOf(-now / 1000.0, (columnMin ?: Double.POSITIVE_INFINITY) - 1.0) - index * 0.001

fun importedPerson(
    batch: ImportBatch,
    response: RawResponse,
    fields: List<OnboardingField>,
    arrivalColumnId: String,
    order: Double,
    now: Long,
): OnboardingPerson = OnboardingPerson(
    id = responseDocId(batch.kind, batch.sourceId, response.responseId),
    status = OnboardingStatus.ACTIVE,
    columnId = arrivalColumnId,
    order = order,
    seen = false,
    createdAt = now,
    archivedAt = 0L,
    lastModified = now,
    source = OnboardingSource(batch.kind, response.responseId, if (response.receivedAt == 0L) now else response.receivedAt),
    fields = answersToFields(response.answers, fields, batch.keyToField),
    edited = emptySet(),
    checks = emptyMap(),
    note = "",
)
