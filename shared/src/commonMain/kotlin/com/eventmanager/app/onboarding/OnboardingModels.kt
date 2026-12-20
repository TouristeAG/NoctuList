package com.eventmanager.app.onboarding

object OnboardingPaths {
    const val PEOPLE = "onboardingPeople"
    const val CONFIG = "onboardingConfig"
    const val BOARD = "board"
    const val FIELDS = "fields"
    const val SOURCE = "source"
    const val INTAKE = "intake"
    const val SERVER = "server"
    const val PRIVATE = "onboardingPrivate"
    const val WEBHOOK = "webhook"

    /** Refused by the current rules for every read and write; see [OnboardingRulesProbe]. */
    const val RULES_PROBE = "rulesProbe"
}

object OnboardingLimits {
    const val COLUMNS = 12
    const val CHECKS = 8
    const val FIELDS = 60
    const val TEXT = 2000
    const val QUESTION_LABEL = 200
}

enum class OnboardingStatus { ACTIVE, ARCHIVED, DELETED }

enum class OnboardingSourceKind { GOOGLE_FORMS, GOOGLE_SHEETS, WEBHOOK, CSV, MANUAL }

enum class OnboardingTarget { FIRST_NAME, LAST_NAME, FULL_NAME, EMAIL, PHONE, BIRTH_DATE, AGE, GENDER, CUSTOM }

data class OnboardingSource(
    val kind: OnboardingSourceKind,
    val responseId: String = "",
    val receivedAt: Long = 0L,
)

data class OnboardingMark(val on: Boolean, val at: Long, val by: String)

/** Stored state of the card's NoctuList account. TO_REVIEW is read but never written: it is derived from the form. */
enum class OnboardingAccountState { NONE, FORM_SENT, TO_REVIEW, ACTIVE, REFUSED }

/** `noctulist` on the card: the form sent, the volunteer created, when, and the login uid once known. */
data class OnboardingAccount(
    val state: OnboardingAccountState = OnboardingAccountState.NONE,
    val formId: String = "",
    val volunteerId: String = "",
    val at: Long = 0L,
    val uid: String = "",
)

/**
 * Stored state of the card's Google Workspace account. [UNKNOWN]: a block this version cannot read (a state from a
 * newer version): the card counts as taken, nothing is created, tied or written there. Never stored.
 */
enum class WorkspaceState { NONE, CREATED, MAIL_SENT, DONE, UNKNOWN }

/**
 * `workspace` on the card: never the password, only the address, when it was created and mailed, and what is left
 * to do after the creation: the groups the person is still to be added to ([pendingGroups], their addresses) and
 * whether the card's photo is still to be put on the account ([pendingPhoto]).
 */
data class WorkspaceAccount(
    val state: WorkspaceState = WorkspaceState.NONE,
    val email: String = "",
    val at: Long = 0L,
    val mailAt: Long = 0L,
    val pendingGroups: List<String> = emptyList(),
    val pendingPhoto: Boolean = false,
    /** Written while the simulated Workspace was on: not a real account. Absent on a card: false. */
    val sim: Boolean = false,
) {
    /** Something is left to do after the creation. */
    val hasPending: Boolean get() = pendingGroups.isNotEmpty() || pendingPhoto
}

/**
 * The block as this device sees and checks it: outside the simulation ([simulated] false) a block the simulated
 * Workspace wrote is no account at all, so a real account can take its place.
 */
fun WorkspaceAccount.seenIn(simulated: Boolean): WorkspaceAccount = if (sim && !simulated) WorkspaceAccount() else this

/** What a write of the card's `workspace` did ([OnboardingService.setWorkspace]). */
sealed interface WorkspaceWrite {
    /** Written; [workspace] is what the card now holds (the state may have been kept higher than asked). */
    data class Saved(val workspace: WorkspaceAccount) : WorkspaceWrite

    /** Refused: the card already holds another account, or another creation of it; [stored] is what it holds. */
    data class Conflict(val stored: WorkspaceAccount) : WorkspaceWrite

    /** Not written: the card is unknown or gone, or the write itself failed. */
    data object Failed : WorkspaceWrite
}

/** The card as the server holds it at the moment of asking ([OnboardingService.workspaceOnServer]). */
sealed interface ServerCard {
    data class Found(val active: Boolean, val workspace: WorkspaceAccount) : ServerCard

    /** No such card, or a tombstone. */
    data object Gone : ServerCard

    /** The server could not be asked. */
    data object Unreadable : ServerCard
}

/**
 * Whether [next] may replace [stored] on a card: a first account only on a card without one, and afterwards only
 * the same account (same address, same creation time), never at a lower state. The address never changes once set.
 * [stored] is seen as on this device ([seenIn]): outside the simulation a simulated record counts as no account;
 * in the simulation a real record is never written over. A block of a newer version ([WorkspaceState.UNKNOWN]) is
 * never written over, and that state is never written.
 */
internal fun workspaceWriteAllowed(stored: WorkspaceAccount, next: WorkspaceAccount, simulated: Boolean = false): Boolean {
    if (next.state == WorkspaceState.NONE || next.state == WorkspaceState.UNKNOWN) return false
    val shown = stored.seenIn(simulated)
    if (shown.state == WorkspaceState.UNKNOWN) return false
    if (shown.state == WorkspaceState.NONE) return next.state == WorkspaceState.CREATED
    if (shown.sim != next.sim) return false
    return sameWorkspaceRecord(shown, next) && next.state >= shown.state
}

/** [workspaceWriteAllowed], and the mail date the card holds is not newer: the date never moves back. */
internal fun workspaceWriteAsIs(stored: WorkspaceAccount, next: WorkspaceAccount, simulated: Boolean = false): Boolean {
    if (!workspaceWriteAllowed(stored, next, simulated)) return false
    val shown = stored.seenIn(simulated)
    return shown.state == WorkspaceState.NONE || next.mailAt >= shown.mailAt
}

/** The same creation: the same address (case ignored) written at the same time. */
internal fun sameWorkspaceRecord(a: WorkspaceAccount, b: WorkspaceAccount): Boolean =
    a.email.trim().equals(b.email.trim(), ignoreCase = true) && a.at == b.at

data class OnboardingPerson(
    val id: String,
    val status: OnboardingStatus,
    val columnId: String,
    val order: Double,
    val seen: Boolean,
    val createdAt: Long,
    val archivedAt: Long,
    val lastModified: Long,
    val source: OnboardingSource,
    val fields: Map<String, String>,
    val edited: Set<String>,
    val checks: Map<String, OnboardingMark>,
    val note: String,
    val account: OnboardingAccount = OnboardingAccount(),
    val workspace: WorkspaceAccount = WorkspaceAccount(),
)

data class OnboardingColumn(val id: String, val name: String)

data class OnboardingCheck(val id: String, val name: String)

data class OnboardingBoard(
    val columns: List<OnboardingColumn>,
    val arrivalColumnId: String,
    val checks: List<OnboardingCheck>,
)

data class OnboardingField(
    val id: String,
    val label: String,
    val target: OnboardingTarget,
    val primary: Boolean,
    val active: Boolean,
    val sourceKey: String,
)

/** Localised names used the first time an organisation opens the space. */
data class OnboardingDefaultNames(
    val columns: List<String>,
    val checks: List<String>,
    val firstName: String,
    val lastName: String,
    val email: String,
    val phone: String,
)
