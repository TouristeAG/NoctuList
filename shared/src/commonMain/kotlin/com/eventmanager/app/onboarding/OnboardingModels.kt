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

/** Stored state of the card's Google Workspace account. */
enum class WorkspaceState { NONE, CREATED, MAIL_SENT, DONE }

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
) {
    /** Something is left to do after the creation. */
    val hasPending: Boolean get() = pendingGroups.isNotEmpty() || pendingPhoto
}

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
