package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.firestoreMillis
import com.eventmanager.app.portal.firestoreMillisOf

internal const val SCHEMA = 1L

fun cleanText(value: String): String = value.trim().take(OnboardingLimits.TEXT)

internal fun Any?.asString(): String = this as? String ?: ""

/** A time or a count, as a number or as the digit string GitLive sometimes stores on desktop. */
internal fun Any?.asLong(): Long = firestoreMillisOf(this) ?: 0L

private fun Any?.asDouble(): Double = (this as? Number)?.toDouble() ?: (this as? String)?.toDoubleOrNull() ?: 0.0

internal fun Any?.asMap(): Map<String, Any?>? {
    val raw = this as? Map<*, *> ?: return null
    return raw.entries.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }.toMap()
}

internal fun Any?.asList(): List<Any?> = (this as? List<*>) ?: emptyList()

internal fun schemaOk(map: Map<String, Any?>): Boolean = map["schema"].let { it != null && it.asLong() == SCHEMA }

internal inline fun <reified E : Enum<E>> enumOrNull(name: Any?): E? =
    (name as? String)?.let { n -> enumValues<E>().firstOrNull { it.name == n } }

private fun sourceToMap(source: OnboardingSource): Map<String, Any?> = mapOf(
    "kind" to source.kind.name,
    "responseId" to source.responseId,
    "receivedAt" to firestoreMillis(source.receivedAt),
)

/** Longest id kept in `noctulist`: form ids, volunteer ids and uids are far shorter. */
internal const val ACCOUNT_TEXT = 64

/** Lenient: a missing map, a non-map or an unknown state give the default account. */
internal fun accountFromMap(raw: Any?): OnboardingAccount {
    val m = raw.asMap() ?: return OnboardingAccount()
    val state = enumOrNull<OnboardingAccountState>(m["state"]) ?: return OnboardingAccount()
    return OnboardingAccount(
        state = state,
        formId = m["formId"].asString().take(ACCOUNT_TEXT),
        volunteerId = m["volunteerId"].asString().take(ACCOUNT_TEXT),
        at = m["at"].asLong(),
        uid = m["uid"].asString().take(ACCOUNT_TEXT),
    )
}

/** All five keys, so a merge write never leaves a stale value. TO_REVIEW is stored as FORM_SENT. */
internal fun accountToMap(account: OnboardingAccount): Map<String, Any?> = mapOf(
    "state" to (if (account.state == OnboardingAccountState.TO_REVIEW) OnboardingAccountState.FORM_SENT else account.state).name,
    "formId" to account.formId.trim().take(ACCOUNT_TEXT),
    "volunteerId" to account.volunteerId.trim().take(ACCOUNT_TEXT),
    "at" to firestoreMillis(account.at),
    "uid" to account.uid.trim().take(ACCOUNT_TEXT),
)

/** Longest address kept in `workspace`, as an e-mail address can be. */
internal const val WORKSPACE_EMAIL = 254

/** Most groups kept in `workspace.pendingGroups`; the creation window never ticks more. */
const val WORKSPACE_PENDING_GROUPS = 50

/**
 * Group addresses as kept on the card: trimmed, not empty, no longer than an address can be, each address once
 * (case ignored), at most [WORKSPACE_PENDING_GROUPS]. Anything that is not text is left out.
 */
internal fun cleanGroupAddresses(raw: List<Any?>): List<String> =
    raw.asSequence()
        .mapNotNull { (it as? String)?.trim() }
        .filter { it.isNotEmpty() && it.length <= WORKSPACE_EMAIL }
        .distinctBy { it.lowercase() }
        .take(WORKSPACE_PENDING_GROUPS)
        .toList()

/**
 * Lenient: a missing, empty or non-map block gives no account; an older card has nothing left, and no `sim` is a real
 * account. A block with something in it but a state this version does not know (a newer version) is
 * [WorkspaceState.UNKNOWN]: taken, never written over.
 */
internal fun workspaceFromMap(raw: Any?): WorkspaceAccount {
    val m = raw.asMap()?.takeIf { it.isNotEmpty() } ?: return WorkspaceAccount()
    val state = enumOrNull<WorkspaceState>(m["state"])?.takeIf { it != WorkspaceState.UNKNOWN }
        ?: return WorkspaceAccount(state = WorkspaceState.UNKNOWN, email = m["email"].asString().trim().take(WORKSPACE_EMAIL), sim = m["sim"] == true)
    return WorkspaceAccount(
        state = state,
        email = m["email"].asString().trim().take(WORKSPACE_EMAIL),
        at = m["at"].asLong(),
        mailAt = m["mailAt"].asLong(),
        pendingGroups = cleanGroupAddresses(m["pendingGroups"].asList()),
        pendingPhoto = m["pendingPhoto"] == true,
        sim = m["sim"] == true,
    )
}

/** All seven keys, so a merge write never leaves a stale value (a list is replaced whole by a merge). */
internal fun workspaceToMap(workspace: WorkspaceAccount): Map<String, Any?> = mapOf(
    "state" to workspace.state.name,
    "email" to workspace.email.trim().take(WORKSPACE_EMAIL),
    "at" to firestoreMillis(workspace.at),
    "mailAt" to firestoreMillis(workspace.mailAt),
    "pendingGroups" to cleanGroupAddresses(workspace.pendingGroups),
    "pendingPhoto" to workspace.pendingPhoto,
    "sim" to workspace.sim,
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
        account = accountFromMap(map["noctulist"]),
        workspace = workspaceFromMap(map["workspace"]),
    )
}

/** `noctulist` and `workspace` are written only when they differ from the default, so older cards keep their shape. */
fun personToMap(person: OnboardingPerson): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "lastModified" to firestoreMillis(person.lastModified),
    "status" to person.status.name,
    "columnId" to person.columnId,
    "order" to person.order,
    "seen" to person.seen,
    "createdAt" to firestoreMillis(person.createdAt),
    "archivedAt" to firestoreMillis(person.archivedAt),
    "source" to sourceToMap(person.source),
    "fields" to person.fields.mapValues { cleanText(it.value) },
    "edited" to person.edited.associateWith { true },
    "checks" to person.checks.mapValues { (_, m) ->
        mapOf("on" to m.on, "at" to firestoreMillis(m.at), "by" to m.by)
    },
    "note" to cleanText(person.note),
) + (if (person.account == OnboardingAccount()) emptyMap() else mapOf("noctulist" to accountToMap(person.account))) +
    (if (person.workspace == WorkspaceAccount()) emptyMap() else mapOf("workspace" to workspaceToMap(person.workspace)))

fun tombstoneMap(person: OnboardingPerson, now: Long): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "status" to OnboardingStatus.DELETED.name,
    "source" to sourceToMap(person.source),
    "lastModified" to firestoreMillis(now),
)

private fun idNameList(raw: Any?): List<Pair<String, String>> =
    raw.asList().mapNotNull { item ->
        val m = item.asMap() ?: return@mapNotNull null
        val id = m["id"].asString()
        if (id.isBlank()) null else id to m["name"].asString()
    }

fun boardFromMap(map: Map<String, Any?>): OnboardingBoard? {
    if (!schemaOk(map)) return null
    // First of each id wins: a hand-edited document with a repeated id must not break the keyed lists.
    val columns = idNameList(map["columns"])
        .distinctBy { it.first }
        .take(OnboardingLimits.COLUMNS)
        .map { OnboardingColumn(it.first, it.second) }
    if (columns.isEmpty()) return null
    val arrival = map["arrivalColumnId"].asString().takeIf { id -> columns.any { it.id == id } }
        ?: columns.first().id
    val checks = idNameList(map["checks"])
        .distinctBy { it.first }
        .take(OnboardingLimits.CHECKS)
        .map { OnboardingCheck(it.first, it.second) }
    return OnboardingBoard(columns, arrival, checks)
}

fun boardToMap(board: OnboardingBoard, now: Long): Map<String, Any?> = mapOf(
    "schema" to SCHEMA,
    "lastModified" to firestoreMillis(now),
    "columns" to board.columns.take(OnboardingLimits.COLUMNS).map { mapOf("id" to it.id, "name" to it.name) },
    "arrivalColumnId" to board.arrivalColumnId,
    "checks" to board.checks.take(OnboardingLimits.CHECKS).map { mapOf("id" to it.id, "name" to it.name) },
)

fun fieldsFromMap(map: Map<String, Any?>): List<OnboardingField>? {
    if (!schemaOk(map)) return null
    val seen = mutableSetOf<OnboardingTarget>()
    val ids = mutableSetOf<String>()
    return map["fields"].asList().mapNotNull { item ->
        val m = item.asMap() ?: return@mapNotNull null
        val id = m["id"].asString()
        if (id.isBlank() || !ids.add(id)) return@mapNotNull null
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
    "lastModified" to firestoreMillis(now),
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
