package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.WorkspaceAccount
import com.eventmanager.app.onboarding.WorkspaceState
import com.eventmanager.app.portal.PortalInputValidator
import kotlinx.coroutines.sync.Mutex

/**
 * What a creation or a resend gave. The temporary password is carried only here, to be shown once in the window;
 * no [toString] prints it.
 */
sealed interface WorkspaceCreateOutcome {
    /** [password] only when the mail was not sent, so the admin can pass it on. */
    data class Done(val mailSent: Boolean, val password: String?) : WorkspaceCreateOutcome {
        override fun toString(): String = "Done(mailSent=$mailSent, password=${if (password == null) "null" else "***"})"
    }

    /** Google refused; [suggestion] is the next free address when the address is taken. */
    data class Refused(val error: DirectoryError, val status: Int, val suggestion: String?) : WorkspaceCreateOutcome

    /** Google created the account, the card write failed. */
    data class CreatedNotSaved(val password: String) : WorkspaceCreateOutcome {
        override fun toString(): String = "CreatedNotSaved(password=***)"
    }

    data object NotAllowed : WorkspaceCreateOutcome
}

/**
 * Creates a card's Google Workspace account, mails its temporary password, and follows the first sign-in. The order
 * is: Google, the card (`CREATED`), the mail, the card (`MAIL_SENT`). One run per card at a time; nothing is logged.
 */
class WorkspaceAccountActions(
    private val directory: WorkspaceDirectory,
    private val saveCard: suspend (personId: String, workspace: WorkspaceAccount) -> Boolean,
    private val sendMail: suspend (to: String, text: String) -> Boolean,
    private val newPassword: () -> String,
    private val now: () -> Long,
) {
    private val locks = mutableMapOf<String, Mutex>()

    /** What this instance already wrote for a card, so a stale card object cannot start the same step twice. */
    private val written = mutableMapOf<String, WorkspaceState>()

    private fun lockFor(personId: String): Mutex = synchronized(locks) { locks.getOrPut(personId) { Mutex() } }

    private fun stateOf(person: OnboardingPerson): WorkspaceState =
        synchronized(written) { written[person.id] } ?: person.workspace.state

    private fun remember(personId: String, state: WorkspaceState) = synchronized(written) { written[personId] = state }

    private suspend fun <T> once(personId: String, refused: T, block: suspend () -> T): T {
        val lock = lockFor(personId)
        if (!lock.tryLock()) return refused
        return try {
            block()
        } finally {
            lock.unlock()
        }
    }

    suspend fun create(
        person: OnboardingPerson,
        firstName: String,
        lastName: String,
        address: String,
        personalEmail: String,
        mailText: (password: String) -> String,
    ): WorkspaceCreateOutcome = once(person.id, WorkspaceCreateOutcome.NotAllowed) {
        if (stateOf(person) != WorkspaceState.NONE) return@once WorkspaceCreateOutcome.NotAllowed
        val email = PortalInputValidator.cleanEmail(address) ?: return@once WorkspaceCreateOutcome.NotAllowed
        val recovery = PortalInputValidator.cleanEmail(personalEmail).orEmpty()
        val password = newPassword()
        val user = NewWorkspaceUser(email, firstName.trim(), lastName.trim(), password, recovery)
        when (val inserted = directory.insert(user)) {
            is DirectoryResult.Failed -> {
                val suggestion = if (inserted.error == DirectoryError.TAKEN) directory.nextFree(email) else null
                return@once WorkspaceCreateOutcome.Refused(inserted.error, inserted.status, suggestion)
            }
            is DirectoryResult.Ok -> Unit
        }
        val createdAt = now()
        val created = WorkspaceAccount(WorkspaceState.CREATED, email, createdAt, 0L)
        if (!saveCard(person.id, created)) return@once WorkspaceCreateOutcome.CreatedNotSaved(password)
        remember(person.id, WorkspaceState.CREATED)
        if (recovery.isEmpty() || !sendMail(recovery, mailText(password))) {
            return@once WorkspaceCreateOutcome.Done(mailSent = false, password = password)
        }
        if (saveCard(person.id, created.copy(state = WorkspaceState.MAIL_SENT, mailAt = now()))) {
            remember(person.id, WorkspaceState.MAIL_SENT)
        }
        WorkspaceCreateOutcome.Done(mailSent = true, password = null)
    }

    /** A new temporary password, mailed again; only in `CREATED` and `MAIL_SENT`, and only with a valid e-mail. */
    suspend fun resend(person: OnboardingPerson, personalEmail: String, mailText: (String) -> String): WorkspaceCreateOutcome =
        once(person.id, WorkspaceCreateOutcome.NotAllowed) {
            val state = stateOf(person)
            if (state != WorkspaceState.CREATED && state != WorkspaceState.MAIL_SENT) return@once WorkspaceCreateOutcome.NotAllowed
            val email = person.workspace.email.trim()
            if (email.isEmpty()) return@once WorkspaceCreateOutcome.NotAllowed
            val recovery = PortalInputValidator.cleanEmail(personalEmail) ?: return@once WorkspaceCreateOutcome.NotAllowed
            val password = newPassword()
            when (val reset = directory.resetPassword(email, password)) {
                is DirectoryResult.Failed -> return@once WorkspaceCreateOutcome.Refused(reset.error, reset.status, null)
                is DirectoryResult.Ok -> Unit
            }
            if (!sendMail(recovery, mailText(password))) return@once WorkspaceCreateOutcome.Done(mailSent = false, password = password)
            val mailed = person.workspace.copy(state = WorkspaceState.MAIL_SENT, mailAt = now())
            if (saveCard(person.id, mailed)) remember(person.id, WorkspaceState.MAIL_SENT)
            WorkspaceCreateOutcome.Done(mailSent = true, password = null)
        }

    /** Reads the account and marks the card `DONE` once the person signed in and chose a password. */
    suspend fun refresh(person: OnboardingPerson): Boolean = once(person.id, false) {
        val state = stateOf(person)
        if (state != WorkspaceState.CREATED && state != WorkspaceState.MAIL_SENT) return@once false
        val email = person.workspace.email.trim()
        if (email.isEmpty()) return@once false
        val info = (directory.get(email) as? DirectoryResult.Ok)?.value ?: return@once false
        if (!workspaceDone(info)) return@once false
        val done = saveCard(person.id, person.workspace.copy(state = WorkspaceState.DONE))
        if (done) remember(person.id, WorkspaceState.DONE)
        done
    }
}
