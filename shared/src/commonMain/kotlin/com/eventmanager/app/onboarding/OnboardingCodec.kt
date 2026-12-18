package com.eventmanager.app.onboarding

private const val SCHEMA = 1L

fun cleanText(value: String): String = value.trim().take(OnboardingLimits.TEXT)

private fun Any?.asString(): String = this as? String ?: ""

private fun Any?.asLong(): Long = (this as? Number)?.toLong() ?: 0L

private fun Any?.asDouble(): Double = (this as? Number)?.toDouble() ?: 0.0

private fun Any?.asMap(): Map<String, Any?>? {
    val raw = this as? Map<*, *> ?: return null
    return raw.entries.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }.toMap()
}

private fun Any?.asList(): List<Any?> = (this as? List<*>) ?: emptyList()

private fun schemaOk(map: Map<String, Any?>): Boolean = (map["schema"] as? Number)?.toLong() == SCHEMA

private inline fun <reified E : Enum<E>> enumOrNull(name: Any?): E? =
    (name as? String)?.let { n -> enumValues<E>().firstOrNull { it.name == n } }

private fun sourceToMap(source: OnboardingSource): Map<String, Any?> = mapOf(
    "kind" to source.kind.name,
    "responseId" to source.responseId,
    "receivedAt" to source.receivedAt,
)

fun personFromMap(id: String, map: Map<String, Any?>): OnboardingPerson? {
    if (!schemaOk(map)) return null
    val status = enumOrNull<OnboardingStatus>(map["status"]) ?: return null
    val sourceMap = map["source"].asMap()
    val source = OnboardingSource(
        kind = enumOrNull<OnboardingSourceKind>(sourceMap?.get("kind")) ?: OnboardingSourceKind.MANUAL,
        responseId = sourceMap?.get("responseId").asString(),
        receivedAt = sourceMap?.get("receivedAt").asLong(),
    )
    val fields = map["fields"].asMap()
        ?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
        ?.toMap()
        ?: emptyMap()
    // Stored as { fieldId: true } so merge writes from two devices add up; an older list is accepted.
    val editedRaw = map["edited"]
    val edited = editedRaw.asMap()
        ?.filterValues { it == true }
        ?.keys
        ?: editedRaw.asList().filterIsInstance<String>().toSet()
    val checks = map["checks"].asMap()
        ?.mapNotNull { (k, v) ->
            val m = v.asMap() ?: return@mapNotNull null
            k to OnboardingMark(
                on = m["on"] as? Boolean ?: false,
                at = m["at"].asLong(),
                by = m["by"].asString(),
            )
        }
        ?.toMap()
        ?: emptyMap()
    return OnboardingPerson(
        id = id,
        status = status,
        columnId = map["columnId"].asString(),
        order = map["order"].asDouble(),
        seen = map["seen"] as? Boolean ?: false,
        createdAt = map["createdAt"].asLong(),
        archivedAt = map["archivedAt"].asLong(),
        lastModified = map["lastModified"].asLong(),
        source = source,
        fields = fields,
        edited = edited,
        checks = checks,
        note = map["note"].asString(),
    )
}

fun personToMap(person: OnboardingPerson): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "lastModified" to person.lastModified,
    "status" to person.status.name,
    "columnId" to person.columnId,
    "order" to person.order,
    "seen" to person.seen,
    "createdAt" to person.createdAt,
    "archivedAt" to person.archivedAt,
    "source" to sourceToMap(person.source),
    "fields" to person.fields.mapValues { cleanText(it.value) },
    "edited" to person.edited.associateWith { true },
    "checks" to person.checks.mapValues { (_, m) ->
        mapOf("on" to m.on, "at" to m.at, "by" to m.by)
    },
    "note" to cleanText(person.note),
)

fun tombstoneMap(person: OnboardingPerson, now: Long): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "status" to OnboardingStatus.DELETED.name,
    "source" to sourceToMap(person.source),
    "lastModified" to now,
)

private fun idNameList(raw: Any?): List<Pair<String, String>> =
    raw.asList().mapNotNull { item ->
        val m = item.asMap() ?: return@mapNotNull null
        val id = m["id"].asString()
        if (id.isBlank()) null else id to m["name"].asString()
    }

fun boardFromMap(map: Map<String, Any?>): OnboardingBoard? {
    if (!schemaOk(map)) return null
    val columns = idNameList(map["columns"])
        .take(OnboardingLimits.COLUMNS)
        .map { OnboardingColumn(it.first, it.second) }
    if (columns.isEmpty()) return null
    val arrival = map["arrivalColumnId"].asString().takeIf { id -> columns.any { it.id == id } }
        ?: columns.first().id
    val checks = idNameList(map["checks"])
        .take(OnboardingLimits.CHECKS)
        .map { OnboardingCheck(it.first, it.second) }
    return OnboardingBoard(columns, arrival, checks)
}

fun boardToMap(board: OnboardingBoard, now: Long): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "lastModified" to now,
    "columns" to board.columns.take(OnboardingLimits.COLUMNS).map { mapOf("id" to it.id, "name" to it.name) },
    "arrivalColumnId" to board.arrivalColumnId,
    "checks" to board.checks.take(OnboardingLimits.CHECKS).map { mapOf("id" to it.id, "name" to it.name) },
)

fun fieldsFromMap(map: Map<String, Any?>): List<OnboardingField>? {
    if (!schemaOk(map)) return null
    val seen = mutableSetOf<OnboardingTarget>()
    return map["fields"].asList().mapNotNull { item ->
        val m = item.asMap() ?: return@mapNotNull null
        val id = m["id"].asString()
        if (id.isBlank()) return@mapNotNull null
        var target = enumOrNull<OnboardingTarget>(m["target"]) ?: OnboardingTarget.CUSTOM
        if (target != OnboardingTarget.CUSTOM && !seen.add(target)) target = OnboardingTarget.CUSTOM
        OnboardingField(
            id = id,
            label = m["label"].asString(),
            target = target,
            primary = m["primary"] as? Boolean ?: false,
            active = m["active"] as? Boolean ?: true,
            sourceKey = m["sourceKey"].asString(),
        )
    }.take(OnboardingLimits.FIELDS)
}

fun fieldsToMap(fields: List<OnboardingField>, now: Long): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "lastModified" to now,
    "fields" to fields.take(OnboardingLimits.FIELDS).map {
        mapOf(
            "id" to it.id,
            "label" to it.label,
            "target" to it.target.name,
            "primary" to it.primary,
            "active" to it.active,
            "sourceKey" to it.sourceKey,
        )
    },
)
