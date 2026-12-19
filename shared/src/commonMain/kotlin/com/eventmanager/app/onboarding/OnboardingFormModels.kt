package com.eventmanager.app.onboarding

data class OnboardingQuestion(val key: String, val label: String)

/** The one linked form. Never MANUAL or CSV. */
data class OnboardingFormSource(
    val kind: OnboardingSourceKind,
    val sourceId: String,
    val title: String,
    val questions: List<OnboardingQuestion>,
    val timestamped: Boolean = true,
)

enum class OnboardingCheckBy { DEVICE, SERVER }

data class OnboardingIntake(
    val cursor: String = "",
    val lastCheckAt: Long = 0L,
    val lastCheckBy: OnboardingCheckBy = OnboardingCheckBy.DEVICE,
    val lastCheckCount: Int = 0,
    val lastErrorCode: String = "",
    /** [onboardingSourceKey] of the form [cursor] belongs to, "" when none. Read the cursor through [usableCursor]. */
    val sourceKey: String = "",
)

/**
 * `onboardingConfig/server`, written by the scheduled check. [hook]: the reception link answers from the internet
 * through the site (true); it is not reachable there (false: it could not be made public, by an organisation policy
 * or a missing role, or the site no longer routes `/h/` to it); or the server could not tell yet (null). [checkCode]
 * and [checkKey]: the server's own access problem on its last read and the form it is about (see
 * [serverCheckCodeApplies]); [checkAt] the time of that read. [failedWriteRuns]: runs in a row whose cards could not
 * all be saved.
 */
data class OnboardingServerInfo(
    val runAt: Long,
    val account: String,
    val hook: Boolean?,
    val checkCode: String = "",
    val checkKey: String = "",
    val checkAt: Long = 0L,
    val failedWriteRuns: Int = 0,
)
