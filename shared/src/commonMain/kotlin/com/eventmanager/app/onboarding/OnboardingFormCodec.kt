package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.firestoreMillis

private const val SERVER_ALIVE_MS = 45L * 60L * 1000L
private const val ERROR_CODE_MAX = 40

private fun cleanQuestionList(questions: List<OnboardingQuestion>): List<OnboardingQuestion> {
    val seen = mutableSetOf<String>()
    return questions.mapNotNull { q ->
        val key = idTrim(q.key)
        if (key.isEmpty() || !seen.add(key)) return@mapNotNull null
        OnboardingQuestion(key, q.label.trim().take(OnboardingLimits.QUESTION_LABEL))
    }.take(OnboardingLimits.FIELDS)
}

private fun cleanQuestions(raw: List<Any?>): List<OnboardingQuestion> = cleanQuestionList(
    raw.mapNotNull { item ->
        val m = item.asMap() ?: return@mapNotNull null
        OnboardingQuestion(m["key"].asString(), m["label"].asString())
    },
)

fun formSourceFromMap(map: Map<String, Any?>): OnboardingFormSource? {
    if (!schemaOk(map)) return null
    val kind = enumOrNull<OnboardingSourceKind>(map["kind"]) ?: return null
    if (kind == OnboardingSourceKind.MANUAL || kind == OnboardingSourceKind.CSV) return null
    val sourceId = map["sourceId"].asString()
    if (sourceId.isBlank()) return null
    return OnboardingFormSource(
        kind = kind,
        sourceId = sourceId,
        title = map["title"].asString(),
        questions = cleanQuestions(map["questions"].asList()),
        timestamped = map["timestamped"] as? Boolean ?: true,
    )
}

/** The `questions` list of `onboardingConfig/source` as stored. */
internal fun questionsToList(questions: List<OnboardingQuestion>): List<Map<String, String>> =
    cleanQuestionList(questions).map { mapOf("key" to it.key, "label" to it.label) }

fun formSourceToMap(source: OnboardingFormSource, now: Long): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "lastModified" to firestoreMillis(now),
    "kind" to source.kind.name,
    "sourceId" to source.sourceId,
    "title" to source.title,
    "questions" to questionsToList(source.questions),
    "timestamped" to source.timestamped,
)

fun cleanErrorCode(raw: String): String =
    raw.filter { it in 'A'..'Z' || it in '0'..'9' || it == '_' }.take(ERROR_CODE_MAX)

fun intakeFromMap(map: Map<String, Any?>): OnboardingIntake? {
    if (!schemaOk(map)) return null
    return OnboardingIntake(
        cursor = map["cursor"].asString(),
        lastCheckAt = map["lastCheckAt"].asLong(),
        lastCheckBy = enumOrNull<OnboardingCheckBy>(map["lastCheckBy"]) ?: OnboardingCheckBy.DEVICE,
        lastCheckCount = map["lastCheckCount"].asLong().coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
        lastErrorCode = cleanErrorCode(map["lastErrorCode"].asString()),
        sourceKey = map["sourceKey"].asString(),
    )
}

fun intakeToMap(intake: OnboardingIntake, now: Long): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "lastModified" to firestoreMillis(now),
    "cursor" to intake.cursor,
    "lastCheckAt" to firestoreMillis(intake.lastCheckAt),
    "lastCheckBy" to intake.lastCheckBy.name,
    "lastCheckCount" to intake.lastCheckCount,
    "lastErrorCode" to cleanErrorCode(intake.lastErrorCode),
    "sourceKey" to intake.sourceKey,
)

/**
 * Names one form: `{kind}|{sourceId}`, for example `GOOGLE_SHEETS|{spreadsheetId}:{gid}`. Stored in
 * `intake.sourceKey` next to the cursor. The server builds it the same way (vectors: "intake").
 */
fun onboardingSourceKey(kind: OnboardingSourceKind, sourceId: String): String = "${kind.name}|$sourceId"

/** [onboardingSourceKey] of [source], "" when no form is linked. */
fun onboardingSourceKey(source: OnboardingFormSource?): String =
    source?.let { onboardingSourceKey(it.kind, it.sourceId) } ?: ""

/**
 * The stored cursor when it belongs to the linked [source], else "" (read everything again). The only way
 * the device check and the server read the cursor: a cursor of a form linked before is never used for
 * another one, even when the intake reset of the new link has not arrived.
 */
fun usableCursor(intake: OnboardingIntake?, source: OnboardingFormSource?): String {
    if (intake == null || source == null) return ""
    return if (intake.sourceKey == onboardingSourceKey(source)) intake.cursor else ""
}

/** Values of another type read as absent: a note written by a newer or damaged server never crashes the block. */
fun serverInfoFromMap(map: Map<String, Any?>): OnboardingServerInfo? {
    if (!schemaOk(map)) return null
    return OnboardingServerInfo(
        runAt = map["runAt"].asLong(),
        account = map["account"].asString(),
        hook = map["hook"] as? Boolean,
        checkCode = map["checkCode"].asString(),
        checkKey = map["checkKey"].asString(),
        checkAt = map["checkAt"].asLong(),
        failedWriteRuns = map["failedWriteRuns"].asLong().coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
    )
}

/**
 * Whether the server note's access problem is about the form linked now: `checkCode` and `checkKey` are not empty and
 * `checkKey` is [sourceKey]. The server's `serverCheckCodeApplies(note, sourceKey)` is the same.
 */
fun serverCheckCodeApplies(info: OnboardingServerInfo?, sourceKey: String): Boolean =
    info != null && info.checkCode.isNotEmpty() && info.checkKey.isNotEmpty() && info.checkKey == sourceKey

fun serverAlive(info: OnboardingServerInfo?, now: Long): Boolean =
    info != null && info.runAt > 0L && now - info.runAt <= SERVER_ALIVE_MS
