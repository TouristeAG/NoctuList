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

fun formSourceToMap(source: OnboardingFormSource, now: Long): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "lastModified" to firestoreMillis(now),
    "kind" to source.kind.name,
    "sourceId" to source.sourceId,
    "title" to source.title,
    "questions" to cleanQuestionList(source.questions).map { mapOf("key" to it.key, "label" to it.label) },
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
)

fun serverInfoFromMap(map: Map<String, Any?>): OnboardingServerInfo? {
    if (!schemaOk(map)) return null
    return OnboardingServerInfo(
        runAt = map["runAt"].asLong(),
        account = map["account"].asString(),
        hook = map["hook"] as? Boolean ?: false,
    )
}

fun serverAlive(info: OnboardingServerInfo?, now: Long): Boolean =
    info != null && info.runAt > 0L && now - info.runAt <= SERVER_ALIVE_MS
