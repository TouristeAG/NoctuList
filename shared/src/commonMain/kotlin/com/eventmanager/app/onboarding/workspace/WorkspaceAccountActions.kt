package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingStatus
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

    /** The account behind the card may not get a new password from here; nothing was sent to Google. */
    data class NotResettable(val reason: NotResettableReason) : WorkspaceCreateOutcome

    data object NotAllowed : WorkspaceCreateOutcome
}

/**
 * Why a new temporary password is refused. A card's address is not proof that the account belongs to the card, so a
 * password is only reset on an account that was never used, is no administrator, and sits on a verified domain.
 */
enum class NotResettableReason {
    /** The person already signed in; they change their password with Google. */
    SIGNED_IN,

    /** An administrator or delegated administrator of the Workspace. */
    ADMIN,

    /** The address is on none of the verified Workspace domains. */
    DOMAIN,

    /** Google does not know the address any more, or it is now another account's alias (a rename, a group). */
    GONE,

    /** No verified Workspace domain is set in the Noctuspace settings, so no address can be trusted. */
    NO_DOMAINS,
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
    /** The verified Workspace domains (Noctuspace settings); a password is never reset while this is empty. */
    private val verifiedDomains: () -> List<String>,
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
        if (person.status != OnboardingStatus.ACTIVE || stateOf(person) != WorkspaceState.NONE) return@once WorkspaceCreateOutcome.NotAllowed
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

    /**
     * A new temporary password, mailed again; only in `CREATED` and `MAIL_SENT`, on an active card, with a valid
     * e-mail, and only when [resetRefusal] finds nothing against the account. No reset is sent otherwise.
     */
    suspend fun resend(person: OnboardingPerson, personalEmail: String, mailText: (String) -> String): WorkspaceCreateOutcome =
        once(person.id, WorkspaceCreateOutcome.NotAllowed) {
            if (person.status != OnboardingStatus.ACTIVE) return@once WorkspaceCreateOutcome.NotAllowed
            val state = stateOf(person)
            if (state != WorkspaceState.CREATED && state != WorkspaceState.MAIL_SENT) return@once WorkspaceCreateOutcome.NotAllowed
            val email = person.workspace.email.trim()
            if (email.isEmpty()) return@once WorkspaceCreateOutcome.NotAllowed
            val recovery = PortalInputValidator.cleanEmail(personalEmail) ?: return@once WorkspaceCreateOutcome.NotAllowed
            resetRefusal(email)?.let { return@once it }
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

    /**
     * Null when [email] may get a new password: on a verified domain (the list not empty), known to Google under
     * that very address, never signed in, and neither administrator nor delegated administrator. Otherwise the
     * outcome to return; a failed read is returned as Google's error. Only a GET is sent.
     */
    private suspend fun resetRefusal(email: String): WorkspaceCreateOutcome? {
        val domains = verifiedDomains()
        if (domains.isEmpty()) return WorkspaceCreateOutcome.NotResettable(NotResettableReason.NO_DOMAINS)
        if (checkWorkspaceAddress(email, domains) != AddressCheck.OK) {
            return WorkspaceCreateOutcome.NotResettable(NotResettableReason.DOMAIN)
        }
        val info = when (val got = directory.get(email)) {
            is DirectoryResult.Failed -> return if (got.error == DirectoryError.NOT_FOUND) {
                WorkspaceCreateOutcome.NotResettable(NotResettableReason.GONE)
            } else {
                WorkspaceCreateOutcome.Refused(got.error, got.status, null)
            }
            is DirectoryResult.Ok -> got.value
        }
        val reason = when {
            info.isAdmin || info.isDelegatedAdmin -> NotResettableReason.ADMIN
            !info.primaryEmail.equals(email, ignoreCase = true) -> NotResettableReason.GONE
            info.lastLoginMillis != 0L -> NotResettableReason.SIGNED_IN
            else -> return null
        }
        return WorkspaceCreateOutcome.NotResettable(reason)
    }

    /** Reads the account and marks the card `DONE` once the person signed in and chose a password. */
    suspend fun refresh(person: OnboardingPerson): Boolean = once(person.id, false) {
        if (person.status != OnboardingStatus.ACTIVE) return@once false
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
