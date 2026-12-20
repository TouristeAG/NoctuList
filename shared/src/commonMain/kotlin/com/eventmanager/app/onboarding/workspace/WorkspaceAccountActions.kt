package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingStatus
import com.eventmanager.app.onboarding.WorkspaceAccount
import com.eventmanager.app.onboarding.WorkspaceState
import com.eventmanager.app.portal.PortalInputValidator
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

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

    /**
     * The address is taken by an account that was never used, is no administrator, was created less than a day ago
     * with this card's personal address, and no other card shows: this app's own earlier try whose answer was lost.
     * Offered to [WorkspaceAccountActions.attach].
     */
    data class AlreadyThere(val address: String) : WorkspaceCreateOutcome

    /** Refused before asking Google; [reason] when the app can tell why. */
    data class NotAllowed(val reason: NotAllowedReason? = null) : WorkspaceCreateOutcome
}

/** Why a Workspace write did not start, as far as the app can tell. */
enum class NotAllowedReason {
    /** The account creation switch is off in the settings. */
    OFF,

    /** The signed-in account is not the organisation's administrator. */
    NOT_ADMIN,

    /** An app update is required before any write. */
    LOCKED,

    /** The server cannot be reached. */
    OFFLINE,

    /** The card is archived, deleted or gone. */
    CARD,

    /** A run is already going on for this card. */
    BUSY,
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

    /** The account was not made for this card: Google holds another personal address, or another card shows it. */
    OTHER_OWNER,

    /** The card's personal address is no longer the one Google got at the creation: the mail would go elsewhere. */
    OTHER_ADDRESS,
}

/**
 * Creates a card's Google Workspace account, mails its temporary password, and follows the first sign-in. The order
 * is: Google, the card (`CREATED`), the mail, the card (`MAIL_SENT`). One run per card at a time; nothing is logged.
 * From the first call that changes something at Google, a run goes to its end even if its caller is cancelled.
 */
class WorkspaceAccountActions(
    private val directory: WorkspaceDirectory,
    private val saveCard: suspend (personId: String, workspace: WorkspaceAccount) -> Boolean,
    private val sendMail: suspend (to: String, text: String) -> Boolean,
    private val newPassword: () -> String,
    private val now: () -> Long,
    /** The verified Workspace domains (Noctuspace settings); a password is never reset while this is empty. */
    private val verifiedDomains: () -> List<String>,
    /** True when a card other than [personId] (archived included, deleted excluded) shows [address]. */
    private val otherCardHas: (personId: String, address: String) -> Boolean,
    /** How long a mail may take before it counts as not sent and the password is shown. */
    private val mailTimeoutMs: Long = MAIL_TIMEOUT_MS,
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

    /**
     * Creates the account at [address]. When Google says the address is taken, an account there that this app may
     * have made a moment ago (a lost answer) is reported as [WorkspaceCreateOutcome.AlreadyThere]; otherwise the
     * next free address is suggested, searching from [suggestFrom] (the address the last suggestion came from)
     * after the number [suggestAfter].
     */
    suspend fun create(
        person: OnboardingPerson,
        firstName: String,
        lastName: String,
        address: String,
        personalEmail: String,
        suggestFrom: String? = null,
        suggestAfter: Int = 1,
        mailText: (password: String) -> String,
    ): WorkspaceCreateOutcome = once(person.id, WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.BUSY)) {
        if (person.status != OnboardingStatus.ACTIVE) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD)
        if (stateOf(person) != WorkspaceState.NONE) return@once WorkspaceCreateOutcome.NotAllowed()
        val email = PortalInputValidator.cleanEmail(address) ?: return@once WorkspaceCreateOutcome.NotAllowed()
        val recovery = PortalInputValidator.cleanEmail(personalEmail).orEmpty()
        val password = newPassword()
        val user = NewWorkspaceUser(email, firstName.trim(), lastName.trim(), password, recovery)
        var refused: DirectoryResult.Failed? = null
        // Once the insert is sent, Google may have created the account: nothing cuts the run before the card
        // says so and the password has a way out (the mail, or the outcome).
        val done = withContext(NonCancellable) {
            when (val inserted = directory.insert(user)) {
                is DirectoryResult.Failed -> {
                    refused = inserted
                    return@withContext null
                }
                is DirectoryResult.Ok -> Unit
            }
            val created = WorkspaceAccount(WorkspaceState.CREATED, email, now(), 0L)
            if (!saveCard(person.id, created)) return@withContext WorkspaceCreateOutcome.CreatedNotSaved(password)
            remember(person.id, WorkspaceState.CREATED)
            mailAndMark(person.id, created, recovery, password, mailText)
        }
        if (done != null) return@once done
        val failed = refused ?: return@once WorkspaceCreateOutcome.NotAllowed()
        if (failed.error != DirectoryError.TAKEN) return@once WorkspaceCreateOutcome.Refused(failed.error, failed.status, null)
        val existing = (directory.get(email) as? DirectoryResult.Ok)?.value
        if (existing != null && unusedAndRecent(existing, email) && madeForThisCard(person.id, existing, email, recovery)) {
            return@once WorkspaceCreateOutcome.AlreadyThere(email)
        }
        WorkspaceCreateOutcome.Refused(failed.error, failed.status, directory.nextFree(suggestFrom ?: email, suggestAfter))
    }

    /**
     * Ties an account found by [create] ([WorkspaceCreateOutcome.AlreadyThere]) to the card, then gives it a new
     * temporary password: only an account that may be reset ([resetCheck]), that was created less than a day ago,
     * and that was made for this card ([madeForThisCard]). The card is written first, so a reset never happens for
     * an account no card shows.
     */
    suspend fun attach(
        person: OnboardingPerson,
        address: String,
        personalEmail: String,
        mailText: (password: String) -> String,
    ): WorkspaceCreateOutcome = once(person.id, WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.BUSY)) {
        if (person.status != OnboardingStatus.ACTIVE) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD)
        if (stateOf(person) != WorkspaceState.NONE) return@once WorkspaceCreateOutcome.NotAllowed()
        val email = PortalInputValidator.cleanEmail(address) ?: return@once WorkspaceCreateOutcome.NotAllowed()
        val recovery = PortalInputValidator.cleanEmail(personalEmail).orEmpty()
        val info = when (val check = resetCheck(email)) {
            is ResetCheck.Refused -> return@once check.outcome
            is ResetCheck.Allowed -> check.info
        }
        val at = now()
        if (!unusedAndRecent(info, email, at)) return@once WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, null)
        if (!madeForThisCard(person.id, info, email, recovery)) {
            return@once WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_OWNER)
        }
        withContext(NonCancellable) {
            val attached = WorkspaceAccount(WorkspaceState.CREATED, email, at, 0L)
            if (!saveCard(person.id, attached)) return@withContext WorkspaceCreateOutcome.NotAllowed()
            remember(person.id, WorkspaceState.CREATED)
            resetAndMail(person.id, attached, recovery, mailText)
        }
    }

    /**
     * A new temporary password, mailed again; only in `CREATED` and `MAIL_SENT`, on an active card, and only when
     * [resetCheck] finds nothing against the account and the card's personal address is still the one Google got at
     * the creation (when Google holds one). No reset is sent otherwise. Without a personal address the new password
     * is returned, as on a creation.
     */
    suspend fun resend(person: OnboardingPerson, personalEmail: String, mailText: (String) -> String): WorkspaceCreateOutcome =
        once(person.id, WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.BUSY)) {
            if (person.status != OnboardingStatus.ACTIVE) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD)
            val state = stateOf(person)
            if (state != WorkspaceState.CREATED && state != WorkspaceState.MAIL_SENT) return@once WorkspaceCreateOutcome.NotAllowed()
            val email = person.workspace.email.trim()
            if (email.isEmpty()) return@once WorkspaceCreateOutcome.NotAllowed()
            val recovery = PortalInputValidator.cleanEmail(personalEmail).orEmpty()
            val info = when (val check = resetCheck(email)) {
                is ResetCheck.Refused -> return@once check.outcome
                is ResetCheck.Allowed -> check.info
            }
            if (info.recoveryEmail.isNotBlank() && !info.recoveryEmail.trim().equals(recovery, ignoreCase = true)) {
                return@once WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_ADDRESS)
            }
            withContext(NonCancellable) { resetAndMail(person.id, person.workspace, recovery, mailText) }
        }

    /** Sets a new temporary password on [account]'s address, then mails it ([mailAndMark]). */
    private suspend fun resetAndMail(
        personId: String,
        account: WorkspaceAccount,
        recovery: String,
        mailText: (String) -> String,
    ): WorkspaceCreateOutcome {
        val password = newPassword()
        when (val reset = directory.resetPassword(account.email.trim(), password)) {
            is DirectoryResult.Failed -> return WorkspaceCreateOutcome.Refused(reset.error, reset.status, null)
            is DirectoryResult.Ok -> Unit
        }
        return mailAndMark(personId, account, recovery, password, mailText)
    }

    /** Mails [password] to [recovery] and marks the card `MAIL_SENT`; without a mail, the password is returned. */
    private suspend fun mailAndMark(
        personId: String,
        account: WorkspaceAccount,
        recovery: String,
        password: String,
        mailText: (String) -> String,
    ): WorkspaceCreateOutcome {
        val sent = recovery.isNotEmpty() && withTimeoutOrNull(mailTimeoutMs) { sendMail(recovery, mailText(password)) } == true
        if (!sent) {
            return WorkspaceCreateOutcome.Done(mailSent = false, password = password)
        }
        if (saveCard(personId, account.copy(state = WorkspaceState.MAIL_SENT, mailAt = now()))) {
            remember(personId, WorkspaceState.MAIL_SENT)
        }
        return WorkspaceCreateOutcome.Done(mailSent = true, password = null)
    }

    /** An account this app may have just made: [email] is its own address, never used, no admin, made within a day. */
    private fun unusedAndRecent(info: WorkspaceUserInfo, email: String, at: Long = now()): Boolean =
        info.primaryEmail.equals(email, ignoreCase = true) &&
            !info.isAdmin && !info.isDelegatedAdmin &&
            info.lastLoginMillis == 0L &&
            info.creationMillis > 0L && abs(at - info.creationMillis) < RECENT_MS

    /**
     * The account was made by this app for this card: Google holds the personal address the creation sent (this
     * card's), and no other card shows the address (a namesake's card, archived included).
     */
    private fun madeForThisCard(personId: String, info: WorkspaceUserInfo, email: String, recovery: String): Boolean =
        recovery.isNotEmpty() && info.recoveryEmail.trim().equals(recovery, ignoreCase = true) &&
            !otherCardHas(personId, email)

    private sealed interface ResetCheck {
        data class Allowed(val info: WorkspaceUserInfo) : ResetCheck
        data class Refused(val outcome: WorkspaceCreateOutcome) : ResetCheck
    }

    /**
     * Allowed when [email] may get a new password: on a verified domain (the list not empty), known to Google under
     * that very address, never signed in, and neither administrator nor delegated administrator. Otherwise the
     * outcome to return; a failed read is returned as Google's error. Only a GET is sent.
     */
    private suspend fun resetCheck(email: String): ResetCheck {
        fun refuse(reason: NotResettableReason) = ResetCheck.Refused(WorkspaceCreateOutcome.NotResettable(reason))
        val domains = verifiedDomains()
        if (domains.isEmpty()) return refuse(NotResettableReason.NO_DOMAINS)
        if (checkWorkspaceAddress(email, domains) != AddressCheck.OK) return refuse(NotResettableReason.DOMAIN)
        val info = when (val got = directory.get(email)) {
            is DirectoryResult.Failed -> return if (got.error == DirectoryError.NOT_FOUND) {
                refuse(NotResettableReason.GONE)
            } else {
                ResetCheck.Refused(WorkspaceCreateOutcome.Refused(got.error, got.status, null))
            }
            is DirectoryResult.Ok -> got.value
        }
        return when {
            info.isAdmin || info.isDelegatedAdmin -> refuse(NotResettableReason.ADMIN)
            !info.primaryEmail.equals(email, ignoreCase = true) -> refuse(NotResettableReason.GONE)
            info.lastLoginMillis != 0L -> refuse(NotResettableReason.SIGNED_IN)
            else -> ResetCheck.Allowed(info)
        }
    }

    private companion object {
        /** How recent an unused account must be to be taken for the remains of this app's own lost answer. */
        const val RECENT_MS = 24L * 60 * 60 * 1000

        /** The site relay alone may wait 60 s for its answer; the window must not spin longer than this. */
        const val MAIL_TIMEOUT_MS = 45_000L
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
