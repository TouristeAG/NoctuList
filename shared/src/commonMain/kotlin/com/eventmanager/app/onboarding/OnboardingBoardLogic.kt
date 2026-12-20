package com.eventmanager.app.onboarding

import java.text.Normalizer

data class BoardColumn(val column: OnboardingColumn, val cards: List<OnboardingPerson>)

private const val GAP_MIN = 1e-6
private const val DAY_MS = 86_400_000L

private val DEFAULT_COLUMN_IDS = listOf("c_new", "c_contacted", "c_progress", "c_accounts", "c_done")
private val DEFAULT_CHECK_IDS = listOf("k_visit", "k_training")

fun defaultBoard(names: OnboardingDefaultNames): OnboardingBoard = OnboardingBoard(
    columns = DEFAULT_COLUMN_IDS.mapIndexed { i, id ->
        OnboardingColumn(id, names.columns.getOrElse(i) { id })
    },
    arrivalColumnId = DEFAULT_COLUMN_IDS.first(),
    checks = DEFAULT_CHECK_IDS.mapIndexed { i, id ->
        OnboardingCheck(id, names.checks.getOrElse(i) { id })
    },
)

fun defaultFields(names: OnboardingDefaultNames): List<OnboardingField> = listOf(
    OnboardingField("f_first", names.firstName, OnboardingTarget.FIRST_NAME, true, true, ""),
    OnboardingField("f_last", names.lastName, OnboardingTarget.LAST_NAME, true, true, ""),
    OnboardingField("f_email", names.email, OnboardingTarget.EMAIL, true, true, ""),
    OnboardingField("f_phone", names.phone, OnboardingTarget.PHONE, true, true, ""),
)

internal fun valueOf(person: OnboardingPerson, fields: List<OnboardingField>, target: OnboardingTarget): String =
    fields.asSequence()
        .filter { it.active && it.target == target }
        .map { person.fields[it.id].orEmpty().trim() }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()

fun displayName(person: OnboardingPerson, fields: List<OnboardingField>): String {
    val first = valueOf(person, fields, OnboardingTarget.FIRST_NAME)
    val last = valueOf(person, fields, OnboardingTarget.LAST_NAME)
    val both = listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ")
    if (both.isNotEmpty()) return both
    val full = valueOf(person, fields, OnboardingTarget.FULL_NAME)
    if (full.isNotEmpty()) return full
    return valueOf(person, fields, OnboardingTarget.EMAIL)
}

fun initials(name: String): String {
    val letters = name.trim().split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .map { it.first().uppercaseChar() }
    return if (letters.isEmpty()) "?" else letters.joinToString("")
}

internal fun fold(text: String): String =
    Normalizer.normalize(text.trim(), Normalizer.Form.NFD)
        .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        .lowercase()

fun boardColumns(
    board: OnboardingBoard,
    people: List<OnboardingPerson>,
    fields: List<OnboardingField>,
    query: String,
): List<BoardColumn> {
    val needle = fold(query)
    val known = board.columns.map { it.id }.toSet()
    val arrival = board.arrivalColumnId.takeIf { it in known } ?: board.columns.firstOrNull()?.id
    val visible = people.filter { person ->
        person.status == OnboardingStatus.ACTIVE && (
            needle.isEmpty() ||
                fold(displayName(person, fields)).contains(needle) ||
                fold(valueOf(person, fields, OnboardingTarget.EMAIL)).contains(needle)
            )
    }
    val byColumn = visible.groupBy { if (it.columnId in known) it.columnId else arrival }
    val comparator = compareBy<OnboardingPerson> { it.order }.thenByDescending { it.createdAt }
    return board.columns.map { column ->
        BoardColumn(column, byColumn[column.id].orEmpty().sortedWith(comparator))
    }
}

fun orderBetween(before: Double?, after: Double?): Double = when {
    before == null && after == null -> 0.0
    before == null -> after!! - 1.0
    after == null -> before + 1.0
    else -> (before + after) / 2.0
}

fun gapTooTight(before: Double?, after: Double?): Boolean =
    before != null && after != null && (after - before) < GAP_MIN

/**
 * [count] orders, strictly increasing, between [before] and [after] (either may be absent): one apart
 * after [before] or before [after], evenly spread between both. One card gets [orderBetween].
 */
fun spreadOrders(before: Double?, after: Double?, count: Int): List<Double> = when {
    count <= 0 -> emptyList()
    before == null && after == null -> List(count) { it.toDouble() }
    before == null -> List(count) { after!! - count + it }
    after == null -> List(count) { before + 1.0 + it }
    else -> List(count) { before + (after - before) * (it + 1) / (count + 1) }
}

/** True when [count] cards would sit too close between [before] and [after]; for one card, [gapTooTight]. */
fun spreadTooTight(before: Double?, after: Double?, count: Int): Boolean =
    before != null && after != null && (after - before) / (count + 1) < GAP_MIN / 2

/** Whitespace, line breaks and the no-break spaces (U+00A0, U+2007, U+202F) a pasted name can hold. */
private val ACTOR_SPACES = Regex("[\\s\u00A0\u2007\u202F]+")

/** Name stored in a mark's `by`: trimmed, single spaces, at most 60 characters, "" for null or blank. */
fun actorName(raw: String?): String {
    val clean = raw.orEmpty().split(ACTOR_SPACES).filter { it.isNotEmpty() }.joinToString(" ")
    if (clean.length <= ACTOR_NAME_MAX) return clean
    var cut = clean.take(ACTOR_NAME_MAX)
    if (cut.last().isHighSurrogate()) cut = cut.dropLast(1)
    return cut.trimEnd()
}

private const val ACTOR_NAME_MAX = 60

/**
 * Whether the board service should run. [adminOnScreen] is false from the moment the device is back on
 * the welcome screen until an admin authenticates or the admin area composes again; the panel flag alone
 * can stay true after a logout. [reauthPending] is true while an organisation switch waits for the admin to
 * authenticate for the new organisation: nothing of that organisation is read before.
 */
fun onboardingServiceWanted(
    adminPanelActive: Boolean,
    adminOnScreen: Boolean,
    spaceEnabled: Boolean,
    orgId: String,
    reauthPending: Boolean = false,
): Boolean = adminPanelActive && adminOnScreen && spaceEnabled && orgId.isNotBlank() && !reauthPending

/**
 * An organisation switch in the admin area that waits for the admin of the new organisation. [pending] is
 * what keeps the board closed and what the auth screen's Back reads; [previousOrgId] is the organisation
 * the admin had authenticated for, null when the admin was not scoped to any.
 */
data class AdminOrgSwitchState(
    val previousOrgId: String? = null,
    val awaitingAuth: Boolean = false,
    /** A cancel is switching back to [previousOrgId]'s organisation; the switch stays pending until it lands. */
    val isRestoring: Boolean = false,
) {
    val pending: Boolean get() = awaitingAuth || previousOrgId != null || isRestoring

    val orgToRestore: String get() = previousOrgId?.trim().orEmpty()

    /** Back from the auth screen returns to the admin area of [orgToRestore]; otherwise to Welcome. */
    val restoresAdminArea: Boolean get() = orgToRestore.isNotBlank()

    /** Authenticated, cancelled, failed, or the device went back to Welcome. */
    fun cleared(): AdminOrgSwitchState = AdminOrgSwitchState()

    /** What Back on the auth screen does with this switch. */
    fun cancel(): AdminOrgSwitchCancel = when {
        isRestoring -> AdminOrgSwitchCancel.IGNORE
        restoresAdminArea -> AdminOrgSwitchCancel.RESTORE
        else -> AdminOrgSwitchCancel.LEAVE_AREA
    }

    /** While the cancel switches back: still pending, so nothing of either organisation starts. */
    fun restoring(): AdminOrgSwitchState = AdminOrgSwitchState(awaitingAuth = true, isRestoring = true)

    companion object {
        fun started(authOrg: String): AdminOrgSwitchState =
            AdminOrgSwitchState(previousOrgId = authOrg.trim().takeIf { it.isNotBlank() }, awaitingAuth = true)
    }
}

enum class AdminOrgSwitchCancel {
    /** No organisation to return to: the admin area is left (Welcome) before anything is re-evaluated. */
    LEAVE_AREA,

    /** Switch back to the organisation the admin had authenticated for, then return to the admin area. */
    RESTORE,

    /** A restore is already running: a second Back does nothing. */
    IGNORE,
}

fun unseenCount(people: List<OnboardingPerson>): Int =
    people.count { it.status == OnboardingStatus.ACTIVE && !it.seen }

fun archiveCutoff(now: Long, months: Int): Long? =
    if (months <= 0) null else now - months.toLong() * 30 * DAY_MS
