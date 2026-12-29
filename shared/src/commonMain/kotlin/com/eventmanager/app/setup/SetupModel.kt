package com.eventmanager.app.setup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The setup steps, numbered the same way in the Automatic and Manual tabs. */
enum class SetupStepId(val number: Int, val optional: Boolean) {
    TOOLS(0, false),
    LOGIN(1, false),
    PROJECT(2, false),
    DATABASE(3, false),
    OWNERS(4, false),
    RULES(5, false),
    PROVIDERS(6, false),
    CONNECT(7, false),
    SITE(8, true),
    PHOTOS(9, true),
    SERVER(10, true),
    GOOGLE(11, true),
    BACKUPS(12, true),
}

/**
 * The two Firestore backup schedules the Backups step sets up. Retention is the longest Google allows for
 * each: 7 days for daily backups, 14 weeks for weekly ones.
 */
enum class BackupRecurrence(val retention: String, val dayOfWeek: String?) {
    DAILY("7d", null),
    WEEKLY("14w", "SUNDAY"),
}

enum class StepKind { RUN, OPEN, RUN_THEN_OPEN, OPEN_THEN_RUN }

val SetupStepId.kind: StepKind
    get() = when (this) {
        SetupStepId.PROVIDERS, SetupStepId.GOOGLE -> StepKind.OPEN
        SetupStepId.CONNECT -> StepKind.RUN_THEN_OPEN
        SetupStepId.PHOTOS, SetupStepId.SERVER -> StepKind.OPEN_THEN_RUN
        else -> StepKind.RUN
    }

sealed interface StepState {
    data object Todo : StepState
    data class Running(val log: List<String>) : StepState
    data class WaitingRetry(val attempt: Int, val secondsLeft: Int) : StepState
    data object Done : StepState
    data object Skipped : StepState
    data class Error(val error: SetupError) : StepState

    /** The step needs the Blaze plan: the admin picks one of [accounts], nothing is linked before that. */
    data class NeedsBilling(val accounts: List<BillingAccountInfo>) : StepState
}

/** A Cloud Billing account the signed-in admin can link, as `billingAccounts/<id>`. */
data class BillingAccountInfo(val name: String, val displayName: String)

/** What the assistant remembers per project, so it resumes where it stopped. */
@Serializable
data class SetupProgress(
    val projectId: String = "",
    val done: Set<SetupStepId> = emptySet(),
    val confirmed: Set<SetupStepId> = emptySet(),
    val extras: Set<SetupStepId> = emptySet(),
    /**
     * Projects whose server was last deployed by this app with a public reception link (`onboardingHook`): only for
     * those may a site-only deploy route `/h/` to it. A set, so switching projects on one computer forgets nothing.
     * An older app drops this key, so a bundle without the function never gets the rewrite.
     */
    val hookProjects: Set<String> = emptySet(),
    /** Projects where the last server deploy could not make the reception link public. */
    val hookRefusedProjects: Set<String> = emptySet(),
    /** The single project an earlier build stored; read by [decode] into [hookProjects], never written again. */
    val hookProject: String = "",
    /** The single project an earlier build stored; read by [decode] into [hookRefusedProjects], never written again. */
    val hookRefusedProject: String = "",
) {
    /** [pid]'s last server deploy put a public reception link online ([public]) or could not ([public] false). */
    fun withHook(pid: String, public: Boolean): SetupProgress = copy(
        hookProjects = if (public) hookProjects + pid else hookProjects - pid,
        hookRefusedProjects = if (public) hookRefusedProjects - pid else hookRefusedProjects + pid,
    )

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(raw: String): SetupProgress =
            runCatching { json.decodeFromString(serializer(), raw) }.getOrDefault(SetupProgress()).migrated()

        /** Moves the single-project values of an earlier build into the sets. */
        private fun SetupProgress.migrated(): SetupProgress = copy(
            hookProjects = hookProjects + listOf(hookProject).filter { it.isNotBlank() },
            hookRefusedProjects = hookRefusedProjects + listOf(hookRefusedProject).filter { it.isNotBlank() },
            hookProject = "",
            hookRefusedProject = "",
        )
    }
}
