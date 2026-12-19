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

data class OnboardingServerInfo(val runAt: Long, val account: String, val hook: Boolean)
