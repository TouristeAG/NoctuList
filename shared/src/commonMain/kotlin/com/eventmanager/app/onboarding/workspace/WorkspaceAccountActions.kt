package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingStatus
import com.eventmanager.app.onboarding.ServerCard
import com.eventmanager.app.onboarding.WorkspaceAccount
import com.eventmanager.app.onboarding.WorkspaceState
import com.eventmanager.app.onboarding.WorkspaceWrite
import com.eventmanager.app.onboarding.cleanGroupAddresses
import com.eventmanager.app.portal.PortalInputValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * What a creation or a resend gave. The temporary password is carried only here, to be shown once in the window;
 * no [toString] prints it.
 */
sealed interface WorkspaceCreateOutcome {
    /**
     * [password] only when the mail was not sent, so the admin can pass it on; [withheld] when it was not mailed on
     * purpose (Google holds no personal address for the account, so none can be trusted). [followUp]: what the steps
     * after the account (groups, photo) did and what is left.
     */
    data class Done(
        val mailSent: Boolean,
        val password: String?,
        val followUp: WorkspaceFollowUp = WorkspaceFollowUp(),
        val withheld: Boolean = false,
    ) : WorkspaceCreateOutcome {
        override fun toString(): String =
            "Done(mailSent=$mailSent, password=${if (password == null) "null" else "***"}, followUp=$followUp, withheld=$withheld)"
    }

    /** « Terminer »: what was left after a creation was tried again. No password is involved. */
    data class Finished(val followUp: WorkspaceFollowUp) : WorkspaceCreateOutcome

    /**
     * Google refused; [suggestion] is the next free address when the address is taken. [recentUnused]: the address
     * is taken by an account made less than a day ago that never served and that the app cannot tie to this card,
     * so no other address is suggested (it may be an earlier try whose answer was lost). [mayHaveApplied]: no answer
     * came to a new password, which Google may still have set. [retryLater]: the address is taken but Google could
     * not show the account yet (its read lags, or failed): no other address is suggested, try again in a minute.
     */
    data class Refused(
        val error: DirectoryError,
        val status: Int,
        val suggestion: String?,
        val recentUnused: Boolean = false,
        val mayHaveApplied: Boolean = false,
        val retryLater: Boolean = false,
    ) : WorkspaceCreateOutcome

    /** Google created the account, the card write failed; what is left could not be kept on the card. */
    data class CreatedNotSaved(val password: String, val followUp: WorkspaceFollowUp = WorkspaceFollowUp()) : WorkspaceCreateOutcome {
        override fun toString(): String = "CreatedNotSaved(password=***, followUp=$followUp)"
    }

    /**
     * Google created [created], but meanwhile another device gave the card another account, [onCard]: the card keeps
     * it, [created] is tied to no card. Its [password] is shown and mailed to no one; nothing else is done for it.
     */
    data class CreatedConflict(val password: String, val created: String, val onCard: String) : WorkspaceCreateOutcome {
        override fun toString(): String = "CreatedConflict(password=***)"
    }

    /** The card already shows an account, [address], made from another device: nothing was sent to Google. */
    data class CardTaken(val address: String) : WorkspaceCreateOutcome

    /** The account behind the card may not get a new password from here; nothing was sent to Google. */
    data class NotResettable(val reason: NotResettableReason) : WorkspaceCreateOutcome

    /**
     * The address is taken by an account that was never used, is no administrator, was created less than a day ago
     * for this card (its personal address, or without one its name), and no other card shows: this app's own
     * earlier try whose answer was lost. Offered to [WorkspaceAccountActions.attach].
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

    /** No verified Workspace domain is set, so no address can be trusted. */
    NO_DOMAINS,

    /** The card's first or last name is empty, or longer than Google takes. */
    NAMES,

    /** The simulated Workspace acts here and the card shows a real account: it is only shown, never acted on. */
    REAL_ACCOUNT,

    /** The simulated Workspace's scenario names a domain that is not a test one: nothing is created. */
    SIM_DOMAINS,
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

    /** Google did not say whether the account is an administrator: nothing is done to it. */
    ROLE_UNKNOWN,

    /** The password no longer has to be changed at the next sign-in: someone set it since the creation. */
    PASSWORD_CHANGED,

    /** The address is on none of the verified Workspace domains. */
    DOMAIN,

    /** Google does not know the address any more, or it is now another account's alias (a rename, a group). */
    GONE,

    /** Google does not know the account yet: it was created a moment ago and is not known everywhere at once. */
    NOT_YET,

    /** No verified Workspace domain is set in the Noctuspace settings, so no address can be trusted. */
    NO_DOMAINS,

    /** The account was not made for this card: Google holds another personal address, or another card shows it. */
    OTHER_OWNER,

    /** The card's personal address is no longer the one Google got at the creation: the mail would go elsewhere. */
    OTHER_ADDRESS,
}

/**
 * What a creation asks for on top of the account, all from the window or the card: [groups] the addresses of the
 * groups to join, [orgUnitPath] the unit ("" leaves Google's default), [phone] and [recoveryPhone] the card's
 * number ([phoneForDirectory], [recoveryPhoneOf]), [photo] whether the card has a photo to put on the account.
 */
data class WorkspaceExtras(
    val groups: List<String> = emptyList(),
    val orgUnitPath: String = "",
    val phone: String = "",
    val recoveryPhone: String = "",
    val photo: Boolean = false,
)

/** Where a run is, for the window: the account, the welcome mail, the groups ([done] of [total]), the photo. */
sealed interface WorkspaceStep {
    data object Account : WorkspaceStep
    data object Mail : WorkspaceStep
    data class Groups(val done: Int, val total: Int) : WorkspaceStep
    data object Photo : WorkspaceStep
}

/**
 * The photo step: [NONE] nothing to put (no photo asked, or the card has none any more), [ADDED], [LEFT] to try
 * again, [DROPPED] Google cannot take it, [SIGNED_IN] not put because the person already signed in and may have
 * chosen their own.
 */
enum class PhotoOutcome { NONE, ADDED, LEFT, DROPPED, SIGNED_IN }

/**
 * What the steps after the account did. [groupsAdded] includes groups the person already was in; [groupsGone] no
 * longer exist and are not tried again; [groupsLeft] and a [PhotoOutcome.LEFT] photo are kept on the card when
 * [leftSaved]. [needsConsent]: Google asked for its consent again. [detailsDropped]: Google refused the card's
 * phone, the account was created without it.
 */
data class WorkspaceFollowUp(
    val groupsAdded: List<String> = emptyList(),
    val groupsLeft: List<String> = emptyList(),
    val groupsGone: List<String> = emptyList(),
    val photo: PhotoOutcome = PhotoOutcome.NONE,
    val needsConsent: Boolean = false,
    val leftSaved: Boolean = true,
    val detailsDropped: Boolean = false,
) {
    val hasLeft: Boolean get() = groupsLeft.isNotEmpty() || photo == PhotoOutcome.LEFT

    override fun toString(): String =
        "WorkspaceFollowUp(added=${groupsAdded.size}, left=${groupsLeft.size}, gone=${groupsGone.size}, photo=$photo, " +
            "consent=$needsConsent, saved=$leftSaved, details=$detailsDropped)"
}

/** The card's photo: its bytes, [None] when there is none, [Unreadable] when it could not be read now. */
sealed interface WorkspacePhoto {
    class Image(val bytes: ByteArray) : WorkspacePhoto
    data object None : WorkspacePhoto
    data object Unreadable : WorkspacePhoto
}

/**
 * Creates a card's Google Workspace account, mails its temporary password, then adds the person to the groups and
 * puts the card's photo, and follows the first sign-in. The order is: the card read from the server (no account
 * yet), Google, the card (`CREATED`, with everything left to do), the mail, the card (`MAIL_SENT`), the groups, the
 * photo, the card (what is still left). Every card write is a compare-and-set, so two devices never give one card
 * two accounts and a state never goes back. The account insert is the only step that can refuse a creation: from
 * it on the password always comes out (mailed, or in the outcome), whatever fails or hangs after it, and every step
 * after it has a bounded time. One run per card at a time; nothing is logged. From the first call that changes
 * something at Google, a run goes to its end even if its caller is cancelled.
 */
class WorkspaceAccountActions(
    private val directory: WorkspaceDirectory,
    /** Writes the card's block as a compare-and-set ([com.eventmanager.app.onboarding.OnboardingService.setWorkspace]). */
    private val saveCard: suspend (personId: String, workspace: WorkspaceAccount) -> WorkspaceWrite,
    /** The card as the server holds it now, read right before an account is created or tied to it. */
    private val readCard: suspend (personId: String) -> ServerCard,
    private val sendMail: suspend (to: String, text: String) -> Boolean,
    private val newPassword: () -> String,
    private val now: () -> Long,
    /** The verified Workspace domains; nothing is created or reset while this is empty. */
    private val verifiedDomains: () -> List<String>,
    /** True when a card other than [personId] (archived included, deleted excluded) shows [address]. */
    private val otherCardHas: (personId: String, address: String) -> Boolean,
    /** How long a mail may take before it counts as not sent and the password is shown. */
    private val mailTimeoutMs: Long = MAIL_TIMEOUT_MS,
    /** The card's photo, read when the photo step comes. */
    private val photoOf: suspend (personId: String) -> WorkspacePhoto = { WorkspacePhoto.None },
    /** How long one call of a step after the account may take (the photo read included). */
    private val followUpTimeoutMs: Long = FOLLOW_UP_TIMEOUT_MS,
    /** How long all the groups together may take; the groups not reached are left to do. */
    private val followUpBudgetMs: Long = FOLLOW_UP_BUDGET_MS,
    /** The wait before a second try of a group or of the photo (a new account is not known everywhere at once). */
    private val retryDelayMs: Long = RETRY_DELAY_MS,
    /** How long one card read or write may take; past it a creation shows the password. */
    private val cardTimeoutMs: Long = CARD_TIMEOUT_MS,
    /** How long a new password may take at Google; past it the password may or may not have changed. */
    private val resetTimeoutMs: Long = RESET_TIMEOUT_MS,
    /** The simulated Workspace acts here: a real account on a card is only shown, nothing acts on it. */
    private val simulated: Boolean = false,
) {
    private val locks = mutableMapOf<String, Mutex>()

    /** What this instance last wrote (or found) for a card, until the card's snapshot shows it or goes past it. */
    private val written = mutableMapOf<String, WorkspaceAccount>()

    /**
     * The addresses (lower case) this instance sent an insert for and got no usable answer (no answer, a throw, a
     * server error): Google may have created the account. Memory only. Never given a numbered suggestion, and the
     * only addresses an account may be recognised by its name alone ([madeForThisCard]).
     */
    private val lostInserts = mutableSetOf<String>()

    private fun lostInsert(email: String): Boolean = synchronized(lostInserts) { email.lowercase() in lostInserts }

    /** The calls run here, apart from their caller: a call stuck in blocking I/O cannot hold a run past its time. */
    private val calls = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun lockFor(personId: String): Mutex = synchronized(locks) { locks.getOrPut(personId) { Mutex() } }

    /**
     * The card's block as this instance last wrote it, else as the card shows it. Once the card shows what was
     * written, or a later state of the same account, the card wins again.
     */
    private fun latest(person: OnboardingPerson): WorkspaceAccount = synchronized(written) {
        val mine = written[person.id] ?: return@synchronized person.workspace
        val shown = person.workspace
        val passed = shown == mine || (shown.state > mine.state && shown.email.trim().equals(mine.email.trim(), ignoreCase = true))
        if (passed) {
            written.remove(person.id)
            shown
        } else {
            mine
        }
    }

    private fun stateOf(person: OnboardingPerson): WorkspaceState = latest(person).state

    /** In the simulation, a real account (no `sim`) on the card: shown read-only, never acted on. */
    private fun realInSimulation(account: WorkspaceAccount): Boolean =
        simulated && account.state != WorkspaceState.NONE && !account.sim

    /** Why nothing may be created or tied on a card that already shows a block. */
    private fun taken(person: OnboardingPerson): WorkspaceCreateOutcome.NotAllowed =
        WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.REAL_ACCOUNT.takeIf { realInSimulation(latest(person)) })

    /**
     * Forgets what this instance wrote for [personId]: the card's block was removed (« Effacer le compte fictif »),
     * so the card is shown as it is again.
     */
    fun forget(personId: String) {
        synchronized(written) { written.remove(personId) }
    }

    private fun remember(personId: String, account: WorkspaceAccount) = synchronized(written) { written[personId] = account }

    /** One card write, bounded; never throws. What the server holds is remembered either way. */
    private suspend fun save(personId: String, account: WorkspaceAccount): WorkspaceWrite {
        val write = within(cardTimeoutMs) { saveCard(personId, account) } ?: WorkspaceWrite.Failed
        when (write) {
            is WorkspaceWrite.Saved -> remember(personId, write.workspace)
            is WorkspaceWrite.Conflict -> remember(personId, write.stored)
            WorkspaceWrite.Failed -> Unit
        }
        return write
    }

    /** The card as the server holds it, bounded; what it holds is remembered. */
    private suspend fun serverCard(personId: String): ServerCard {
        val card = within(cardTimeoutMs) { readCard(personId) } ?: ServerCard.Unreadable
        if (card is ServerCard.Found && card.workspace.state != WorkspaceState.NONE) remember(personId, card.workspace)
        return card
    }

    /**
     * [block] on [calls], waited for at most [timeoutMs]; null when it takes longer or throws (a cancellation of
     * the block counts as a failure). Only a cancellation of the caller itself goes through.
     */
    private suspend fun <T> within(timeoutMs: Long, block: suspend () -> T): T? {
        val job = calls.async { block() }
        return try {
            withTimeoutOrNull(timeoutMs) { job.await() }
        } catch (e: Exception) {
            if (e is CancellationException && !currentCoroutineContext().isActive) throw e
            null
        } finally {
            if (!job.isCompleted) job.cancel()
        }
    }

    private fun step(onStep: (WorkspaceStep) -> Unit, step: WorkspaceStep) {
        try {
            onStep(step)
        } catch (e: Exception) {
            // The window following the run is never a reason to stop it.
        }
    }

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
     * Creates the account at [address] with [extras]. Refused before Google when no verified domain is set, the
     * address is on none, a name cannot be taken, or the card (read from the server) already shows an account.
     * When Google says the address is taken, an account there that this app may have made a moment ago (a lost
     * answer) is reported as [WorkspaceCreateOutcome.AlreadyThere]; an unused account of the last day that cannot be
     * tied to this card gets no suggestion; otherwise the next free address is suggested, searching from
     * [suggestFrom] (the address the last suggestion came from) after the number [suggestAfter]. When Google refuses
     * the card's phone, the account is created once more without it (a refused insert created nothing). [onStep]
     * follows the run.
     */
    suspend fun create(
        person: OnboardingPerson,
        firstName: String,
        lastName: String,
        address: String,
        personalEmail: String,
        suggestFrom: String? = null,
        suggestAfter: Int = 1,
        extras: WorkspaceExtras = WorkspaceExtras(),
        onStep: (WorkspaceStep) -> Unit = {},
        mailText: (password: String) -> String,
    ): WorkspaceCreateOutcome = once(person.id, WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.BUSY)) {
        if (person.status != OnboardingStatus.ACTIVE) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD)
        if (stateOf(person) != WorkspaceState.NONE) return@once taken(person)
        val email = PortalInputValidator.cleanEmail(address) ?: return@once WorkspaceCreateOutcome.NotAllowed()
        val domains = verifiedDomains()
        if (domains.isEmpty()) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.NO_DOMAINS)
        if (checkWorkspaceAddress(email, domains) != AddressCheck.OK) return@once WorkspaceCreateOutcome.Refused(DirectoryError.DOMAIN, 0, null)
        if (!workspaceNamesUsable(firstName, lastName)) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.NAMES)
        cardFree(person.id)?.let { return@once it }
        val recovery = PortalInputValidator.cleanEmail(personalEmail).orEmpty()
        val password = newPassword()
        val user = NewWorkspaceUser(
            email, firstName.trim(), lastName.trim(), password, recovery,
            orgUnitPath = extras.orgUnitPath.trim(),
            phone = extras.phone.trim(),
            recoveryPhone = extras.recoveryPhone.trim(),
        )
        val groups = cleanGroupAddresses(extras.groups)
        var refused: DirectoryResult.Failed? = null
        // Once the insert is sent, Google may have created the account: nothing cuts the run before the card
        // says so and the password has a way out (the mail, or the outcome).
        val done = withContext(NonCancellable) {
            step(onStep, WorkspaceStep.Account)
            var detailsDropped = false
            var inserted = insert(user)
            if (inserted is DirectoryResult.Failed && inserted.status == 400 && user.hasCardDetails &&
                (inserted.error == DirectoryError.INVALID || inserted.error == DirectoryError.FAILED)
            ) {
                // A 400 created nothing: the details from the card must not cost the account.
                inserted = insert(user.withoutCardDetails())
                detailsDropped = inserted is DirectoryResult.Ok
            }
            when (inserted) {
                is DirectoryResult.Failed -> {
                    if (inserted.error == DirectoryError.NETWORK || inserted.status >= 500) {
                        synchronized(lostInserts) { lostInserts += email.lowercase() }
                    }
                    refused = inserted
                    return@withContext null
                }
                is DirectoryResult.Ok -> Unit
            }
            afterInsert(person.id, email, recovery, password, groups, extras.photo, detailsDropped, onStep, mailText)
        }
        if (done != null) return@once done
        val failed = refused ?: return@once WorkspaceCreateOutcome.NotAllowed()
        if (failed.error != DirectoryError.TAKEN) return@once WorkspaceCreateOutcome.Refused(failed.error, failed.status, null)
        val lost = lostInsert(email)
        val got = within(followUpTimeoutMs) { directory.get(email) } ?: DirectoryResult.Failed(DirectoryError.NETWORK, 0)
        val existing = when (got) {
            is DirectoryResult.Ok -> got.value
            is DirectoryResult.Failed -> {
                // A numbered suggestion, found free by users.get a moment ago and never sent from here before: no
                // user is behind it (a group, a group's alias), so the search goes on after it.
                if (got.error == DirectoryError.NOT_FOUND && suggestFrom != null && !lost) {
                    val next = within(followUpTimeoutMs) { directory.nextFree(suggestFrom, suggestAfter) }
                    return@once WorkspaceCreateOutcome.Refused(failed.error, failed.status, next)
                }
                // Google says taken but cannot show the account (its read lags, or failed): another address could
                // give this person a second account. Nothing is suggested; a minute later the account shows.
                return@once WorkspaceCreateOutcome.Refused(failed.error, failed.status, null, retryLater = true)
            }
        }
        if (unusedAndRecent(existing, email)) {
            if (madeForThisCard(person.id, existing, email, recovery, firstName, lastName)) {
                return@once WorkspaceCreateOutcome.AlreadyThere(email)
            }
            // Fresh, never used, and nothing says whose it is: perhaps an earlier try of this very card.
            if ((existing.recoveryEmail.isBlank() && !otherCardHas(person.id, email)) || lost) {
                return@once WorkspaceCreateOutcome.Refused(failed.error, failed.status, null, recentUnused = true)
            }
        }
        // This device's own insert there got no answer: never a numbered address, the admin chooses.
        if (lost) return@once WorkspaceCreateOutcome.Refused(failed.error, failed.status, null)
        val next = within(followUpTimeoutMs) { directory.nextFree(suggestFrom ?: email, suggestAfter) }
        WorkspaceCreateOutcome.Refused(failed.error, failed.status, next)
    }

    /** The insert; a throw is "no answer", which Google may still have acted on, like any lost answer. */
    private suspend fun insert(user: NewWorkspaceUser): DirectoryResult<Unit> = try {
        directory.insert(user)
    } catch (e: Exception) {
        DirectoryResult.Failed(DirectoryError.NETWORK, 0)
    }

    /**
     * Null when the server says the card is active and shows no account yet; otherwise why nothing may be created
     * or tied to it now.
     */
    private suspend fun cardFree(personId: String): WorkspaceCreateOutcome? = when (val card = serverCard(personId)) {
        ServerCard.Unreadable -> WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.OFFLINE)
        ServerCard.Gone -> WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD)
        is ServerCard.Found -> when {
            !card.active -> WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD)
            card.workspace.state != WorkspaceState.NONE -> WorkspaceCreateOutcome.CardTaken(card.workspace.email.trim())
            else -> null
        }
    }

    /** Where a run after the insert got to, for what a failure still owes the admin. */
    private enum class Reached { CREATED, SAVED, MAILED }

    /**
     * Everything after a successful insert. Never throws: whatever fails, the password comes out (mailed, or in
     * the outcome).
     */
    private suspend fun afterInsert(
        personId: String,
        email: String,
        recovery: String,
        password: String,
        groups: List<String>,
        photo: Boolean,
        detailsDropped: Boolean,
        onStep: (WorkspaceStep) -> Unit,
        mailText: (String) -> String,
    ): WorkspaceCreateOutcome {
        var reached = Reached.CREATED
        return try {
            val created = WorkspaceAccount(WorkspaceState.CREATED, email, now(), 0L, groups, photo)
            val card = when (val write = save(personId, created)) {
                WorkspaceWrite.Failed -> {
                    // The card does not know the account: no mail (the window shows the password), nothing kept to do.
                    val followUp = followUps(personId, created, created, email, groups, photo, accountUsed = false, persist = false, fresh = true, onStep = onStep)
                    return WorkspaceCreateOutcome.CreatedNotSaved(password, followUp.copy(detailsDropped = detailsDropped))
                }
                is WorkspaceWrite.Conflict -> return if (write.stored.email.trim().equals(email, ignoreCase = true)) {
                    // Another device tied this very account to the card meanwhile, and gave it its own password.
                    WorkspaceCreateOutcome.CardTaken(email)
                } else {
                    WorkspaceCreateOutcome.CreatedConflict(password, email, write.stored.email.trim())
                }
                is WorkspaceWrite.Saved -> write.workspace
            }
            reached = Reached.SAVED
            step(onStep, WorkspaceStep.Mail)
            val mail = mailAndMark(personId, card, recovery, password, mailText)
            // A mail step always ends in Done.
            val mailed = mail.outcome as WorkspaceCreateOutcome.Done
            if (mailed.mailSent) reached = Reached.MAILED
            val followUp = followUps(
                personId, mail.stored, mail.target, email, groups, photo,
                accountUsed = false, persist = mail.persist, fresh = true, onStep = onStep,
            )
            mailed.copy(followUp = followUp.copy(detailsDropped = detailsDropped))
        } catch (e: Exception) {
            when (reached) {
                Reached.CREATED -> WorkspaceCreateOutcome.CreatedNotSaved(password)
                Reached.SAVED -> WorkspaceCreateOutcome.Done(mailSent = false, password = password)
                // The card already lists the groups and the photo as left to do.
                Reached.MAILED -> WorkspaceCreateOutcome.Done(
                    mailSent = true,
                    password = null,
                    followUp = WorkspaceFollowUp(groupsLeft = groups, photo = if (photo) PhotoOutcome.LEFT else PhotoOutcome.NONE),
                )
            }
        }
    }

    /**
     * Ties an account found by [create] ([WorkspaceCreateOutcome.AlreadyThere]) to the card, then gives it a new
     * temporary password: only an account that may be reset ([resetCheck]), that was created less than a day ago,
     * that was made for this card ([madeForThisCard], by [firstName] and [lastName] when the card has no personal
     * address), and only while the server shows the card without an account. The card is written first, so a reset
     * never happens for an account no card shows. The [groups] and the photo then follow as on a creation; the unit
     * is not changed.
     */
    suspend fun attach(
        person: OnboardingPerson,
        address: String,
        personalEmail: String,
        groups: List<String> = emptyList(),
        photo: Boolean = false,
        onStep: (WorkspaceStep) -> Unit = {},
        firstName: String = "",
        lastName: String = "",
        mailText: (password: String) -> String,
    ): WorkspaceCreateOutcome = once(person.id, WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.BUSY)) {
        if (person.status != OnboardingStatus.ACTIVE) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD)
        if (stateOf(person) != WorkspaceState.NONE) return@once taken(person)
        val email = PortalInputValidator.cleanEmail(address) ?: return@once WorkspaceCreateOutcome.NotAllowed()
        val recovery = PortalInputValidator.cleanEmail(personalEmail).orEmpty()
        val info = when (val check = resetCheck(email, cardAt = 0L)) {
            is ResetCheck.Refused -> return@once check.outcome
            is ResetCheck.Allowed -> check.info
        }
        val at = now()
        if (!unusedAndRecent(info, email, at)) return@once WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, null)
        if (!madeForThisCard(person.id, info, email, recovery, firstName, lastName)) {
            return@once WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_OWNER)
        }
        cardFree(person.id)?.let { return@once it }
        val wanted = cleanGroupAddresses(groups)
        withContext(NonCancellable) {
            val attached = WorkspaceAccount(WorkspaceState.CREATED, email, at, 0L, wanted, photo)
            val card = when (val write = save(person.id, attached)) {
                WorkspaceWrite.Failed -> return@withContext WorkspaceCreateOutcome.NotAllowed()
                is WorkspaceWrite.Conflict -> return@withContext WorkspaceCreateOutcome.CardTaken(write.stored.email.trim())
                is WorkspaceWrite.Saved -> write.workspace
            }
            step(onStep, WorkspaceStep.Mail)
            val reset = resetAndMail(person.id, card, recovery, withhold = false, mailText = mailText)
            // A refused reset leaves the steps after it to « Terminer »: they are on the card.
            val outcome = reset.outcome as? WorkspaceCreateOutcome.Done ?: return@withContext reset.outcome
            val followUp = followUps(person.id, reset.stored, reset.target, email, wanted, photo, accountUsed = false, persist = reset.persist, fresh = true, onStep = onStep)
            outcome.copy(followUp = followUp)
        }
    }

    /**
     * A new temporary password, mailed again; only in `CREATED` and `MAIL_SENT`, on an active card that no other
     * card shares the address with, and only when [resetCheck] finds nothing against the account and the card's
     * personal address is still the one Google got at the creation. When Google holds no personal address for the
     * account, nothing is mailed: the password is returned for the admin alone. What is left to do stays as it is.
     */
    suspend fun resend(person: OnboardingPerson, personalEmail: String, mailText: (String) -> String): WorkspaceCreateOutcome =
        once(person.id, WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.BUSY)) {
            if (person.status != OnboardingStatus.ACTIVE) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD)
            val account = latest(person)
            if (realInSimulation(account)) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.REAL_ACCOUNT)
            if (account.state != WorkspaceState.CREATED && account.state != WorkspaceState.MAIL_SENT) return@once WorkspaceCreateOutcome.NotAllowed()
            val email = account.email.trim()
            if (email.isEmpty()) return@once WorkspaceCreateOutcome.NotAllowed()
            if (otherCardHas(person.id, email)) return@once WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_OWNER)
            val recovery = PortalInputValidator.cleanEmail(personalEmail).orEmpty()
            val info = when (val check = resetCheck(email, account.at)) {
                is ResetCheck.Refused -> return@once check.outcome
                is ResetCheck.Allowed -> check.info
            }
            // Google holds no personal address: the card's could have been typed by anyone since, so no mail at all.
            val withhold = info.recoveryEmail.isBlank()
            if (!withhold && !info.recoveryEmail.trim().equals(recovery, ignoreCase = true)) {
                return@once WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_ADDRESS)
            }
            withContext(NonCancellable) { resetAndMail(person.id, account, recovery, withhold, mailText).outcome }
        }

    /**
     * « Terminer »: tries again what a creation left on the card (its groups, its photo). Only for the account this
     * card shows, on a verified domain, that no other card shows and that is no administrator ([finishCheck]); never
     * a new password, nothing removed. Adding a member twice is harmless, so a repeated run changes nothing more. A
     * photo is only put on an account that was never used: after a sign-in the person may have chosen their own.
     */
    suspend fun finish(person: OnboardingPerson, onStep: (WorkspaceStep) -> Unit = {}): WorkspaceCreateOutcome =
        once(person.id, WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.BUSY)) {
            if (person.status != OnboardingStatus.ACTIVE) return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD)
            if (realInSimulation(person.workspace) || realInSimulation(latest(person))) {
                return@once WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.REAL_ACCOUNT)
            }
            // The further of the two: another device may have marked the card « Compte actif » since this one wrote.
            val state = maxOf(stateOf(person), person.workspace.state)
            if (state == WorkspaceState.NONE || state == WorkspaceState.UNKNOWN) return@once WorkspaceCreateOutcome.NotAllowed()
            // Right after a creation the card on screen may not show the account yet: what this instance wrote does.
            val shown = person.workspace.takeIf { it.email.isNotBlank() } ?: latest(person)
            val email = shown.email.trim()
            if (email.isEmpty() || !shown.hasPending) return@once WorkspaceCreateOutcome.NotAllowed()
            val info = when (val check = finishCheck(person.id, email, shown.at)) {
                is ResetCheck.Refused -> return@once check.outcome
                is ResetCheck.Allowed -> check.info
            }
            withContext(NonCancellable) {
                // Never another address than the one checked: what this instance wrote only when it is that account.
                val mine = latest(person).takeIf { it.email.trim().equals(email, ignoreCase = true) } ?: shown
                val base = mine.copy(state = maxOf(state, mine.state), pendingGroups = shown.pendingGroups, pendingPhoto = shown.pendingPhoto)
                val followUp = try {
                    followUps(
                        person.id, base, base, email, shown.pendingGroups, shown.pendingPhoto,
                        accountUsed = info.lastLoginMillis != 0L, persist = true, fresh = recent(shown.at), onStep = onStep,
                    )
                } catch (e: Exception) {
                    WorkspaceFollowUp(groupsLeft = shown.pendingGroups, photo = if (shown.pendingPhoto) PhotoOutcome.LEFT else PhotoOutcome.NONE)
                }
                WorkspaceCreateOutcome.Finished(followUp)
            }
        }

    /**
     * « Ignorer le reste »: the groups and the photo a creation left are no longer to do; the card keeps its account.
     * True when the card now says nothing is left.
     */
    suspend fun dismissPending(person: OnboardingPerson): Boolean = once(person.id, false) {
        if (person.status != OnboardingStatus.ACTIVE) return@once false
        val shown = person.workspace.takeIf { it.email.isNotBlank() } ?: latest(person)
        if (realInSimulation(shown) || realInSimulation(latest(person))) return@once false
        if (shown.state == WorkspaceState.NONE || shown.state == WorkspaceState.UNKNOWN) return@once false
        if (!shown.hasPending) return@once true
        val mine = latest(person).takeIf { it.email.trim().equals(shown.email.trim(), ignoreCase = true) } ?: shown
        val cleared = mine.copy(state = maxOf(mine.state, shown.state), pendingGroups = emptyList(), pendingPhoto = false)
        withContext(NonCancellable) { save(person.id, cleared) is WorkspaceWrite.Saved }
    }

    /** What a mail or a reset leaves: what the card holds, what it should hold, whether to write there, the outcome. */
    private data class Marked(
        val stored: WorkspaceAccount,
        val target: WorkspaceAccount,
        val persist: Boolean,
        val outcome: WorkspaceCreateOutcome,
    )

    /**
     * Sets a new temporary password on [account]'s address, then mails it ([mailAndMark]), or, with [withhold],
     * returns it without any mail. No answer from Google is said: the password may have changed all the same.
     */
    private suspend fun resetAndMail(
        personId: String,
        account: WorkspaceAccount,
        recovery: String,
        withhold: Boolean,
        mailText: (String) -> String,
    ): Marked {
        val password = newPassword()
        val reset = within(resetTimeoutMs) { directory.resetPassword(account.email.trim(), password) }
        val failed = when (reset) {
            null -> WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null, mayHaveApplied = true)
            is DirectoryResult.Failed -> WorkspaceCreateOutcome.Refused(
                reset.error, reset.status, null, mayHaveApplied = reset.error == DirectoryError.NETWORK,
            )
            is DirectoryResult.Ok -> null
        }
        if (failed != null) return Marked(account, account, persist = true, outcome = failed)
        if (withhold) return Marked(account, account, persist = true, outcome = WorkspaceCreateOutcome.Done(false, password, withheld = true))
        return try {
            mailAndMark(personId, account, recovery, password, mailText)
        } catch (e: Exception) {
            Marked(account, account, persist = true, outcome = WorkspaceCreateOutcome.Done(mailSent = false, password = password))
        }
    }

    /**
     * Mails [password] to [recovery] and marks the card `MAIL_SENT`; without a mail, the password is returned. When
     * the mark could not be written, the card should still get it ([Marked.target]): the next write carries it.
     */
    private suspend fun mailAndMark(
        personId: String,
        account: WorkspaceAccount,
        recovery: String,
        password: String,
        mailText: (String) -> String,
    ): Marked {
        val sent = recovery.isNotEmpty() && within(mailTimeoutMs) { sendMail(recovery, mailText(password)) } == true
        if (!sent) return Marked(account, account, persist = true, outcome = WorkspaceCreateOutcome.Done(mailSent = false, password = password))
        val mailed = account.copy(state = maxOf(account.state, WorkspaceState.MAIL_SENT), mailAt = now())
        val done = WorkspaceCreateOutcome.Done(mailSent = true, password = null)
        return when (val write = save(personId, mailed)) {
            is WorkspaceWrite.Saved -> Marked(write.workspace, write.workspace, persist = true, outcome = done)
            WorkspaceWrite.Failed -> Marked(account, mailed, persist = true, outcome = done)
            // The card holds another account now: nothing more is written there.
            is WorkspaceWrite.Conflict -> Marked(write.stored, write.stored, persist = false, outcome = done)
        }
    }

    /**
     * The steps after the account, on [email]: [groups], then the photo when [photo]. Each call has
     * [followUpTimeoutMs] and one more try when Google may only be late; the groups together have
     * [followUpBudgetMs]. A refused consent or a disabled API stops the groups at once (every next one would be
     * refused the same way); any other refusal leaves that group to do and goes on with the next. [fresh]: the
     * account was made a moment ago, so a photo Google refuses may only be early. With [persist], [target] with
     * what is left is written on the card when it differs from [stored], what the card holds. Never throws.
     */
    private suspend fun followUps(
        personId: String,
        stored: WorkspaceAccount,
        target: WorkspaceAccount,
        email: String,
        groups: List<String>,
        photo: Boolean,
        accountUsed: Boolean,
        persist: Boolean,
        fresh: Boolean,
        onStep: (WorkspaceStep) -> Unit,
    ): WorkspaceFollowUp {
        val added = mutableListOf<String>()
        val gone = mutableListOf<String>()
        var needsConsent = false
        if (groups.isNotEmpty()) {
            withTimeoutOrNull(followUpBudgetMs) {
                for ((index, group) in groups.withIndex()) {
                    step(onStep, WorkspaceStep.Groups(index, groups.size))
                    when (val result = addMember(group, email)) {
                        MemberResult.Added -> added += group
                        MemberResult.Gone -> gone += group
                        is MemberResult.Failed -> if (result.error in ACCOUNT_WIDE) {
                            needsConsent = result.error == DirectoryError.NO_CONSENT
                            break
                        }
                    }
                }
            }
        }
        val left = groups.filter { it !in added && it !in gone }
        var photoOutcome = PhotoOutcome.NONE
        if (photo) {
            step(onStep, WorkspaceStep.Photo)
            val (outcome, consent) = if (accountUsed) PhotoOutcome.SIGNED_IN to false else putPhoto(personId, email, fresh)
            photoOutcome = outcome
            if (consent) needsConsent = true
        }
        val photoLeft = photoOutcome == PhotoOutcome.LEFT
        var leftSaved = !persist && left.isEmpty() && !photoLeft
        if (persist) {
            val updated = target.copy(pendingGroups = left, pendingPhoto = photoLeft)
            leftSaved = updated == stored || save(personId, updated) is WorkspaceWrite.Saved
        }
        return WorkspaceFollowUp(
            groupsAdded = added,
            groupsLeft = left,
            groupsGone = gone,
            photo = photoOutcome,
            needsConsent = needsConsent,
            leftSaved = leftSaved,
        )
    }

    /** One group, with a second try when Google may only be late (a new account, a rate limit, a lost answer). */
    private suspend fun addMember(group: String, email: String): MemberResult {
        var result: MemberResult = MemberResult.Failed(DirectoryError.NETWORK, 0)
        repeat(2) { attempt ->
            if (attempt > 0) delay(retryDelayMs)
            result = within(followUpTimeoutMs) { directory.addMember(group, email) } ?: MemberResult.Failed(DirectoryError.NETWORK, 0)
            val failed = result as? MemberResult.Failed ?: return result
            if (failed.error in NO_SECOND_TRY) return result
        }
        return result
    }

    /**
     * Reads the card's photo and puts it on [email]; a photo Google cannot take is dropped, a failure is left. On a
     * [fresh] account a refusal from Google is left too: the account may not be known everywhere yet. The second
     * value is true when Google asked for its consent again.
     */
    private suspend fun putPhoto(personId: String, email: String, fresh: Boolean): Pair<PhotoOutcome, Boolean> {
        val image = when (val read = within(followUpTimeoutMs) { photoOf(personId) } ?: WorkspacePhoto.Unreadable) {
            WorkspacePhoto.None -> return PhotoOutcome.NONE to false
            WorkspacePhoto.Unreadable -> return PhotoOutcome.LEFT to false
            is WorkspacePhoto.Image -> read.bytes
        }
        repeat(2) { attempt ->
            if (attempt > 0) delay(retryDelayMs)
            val result = within(followUpTimeoutMs) { directory.setPhoto(email, image) } ?: DirectoryResult.Failed(DirectoryError.NETWORK, 0)
            if (result is DirectoryResult.Ok) return PhotoOutcome.ADDED to false
            val failed = result as DirectoryResult.Failed
            when {
                // Status 0: refused here, before any call (not a JPEG or a PNG, too big): it never will be taken.
                failed.error == DirectoryError.INVALID && (failed.status == 0 || !fresh) -> return PhotoOutcome.DROPPED to false
                failed.error in NO_SECOND_TRY -> return PhotoOutcome.LEFT to (failed.error == DirectoryError.NO_CONSENT)
            }
        }
        return PhotoOutcome.LEFT to false
    }

    /** Within [FRESH_MS] of [at]: an account Google may not know everywhere yet. */
    private fun recent(at: Long): Boolean = at > 0L && abs(now() - at) < FRESH_MS

    /**
     * An account this app may have just made: [email] is its own address, Google says it is no administrator, it
     * was never used and must still change its password, made within a day.
     */
    private fun unusedAndRecent(info: WorkspaceUserInfo, email: String, at: Long = now()): Boolean =
        info.primaryEmail.equals(email, ignoreCase = true) &&
            info.adminKnown && !info.isAdmin && !info.isDelegatedAdmin &&
            info.lastLoginMillis == 0L && info.mustChangePassword &&
            info.creationMillis > 0L && abs(at - info.creationMillis) < RECENT_MS

    /**
     * The account was made by this app for this card, and no other card shows the address (a namesake's card,
     * archived included): Google holds the personal address the creation sent (this card's), or, for a card without
     * one, Google holds none either and the same first and last name, and this device sent an insert for that very
     * address that got no answer ([lostInserts]): a name alone is no proof otherwise.
     */
    private fun madeForThisCard(
        personId: String,
        info: WorkspaceUserInfo,
        email: String,
        recovery: String,
        firstName: String,
        lastName: String,
    ): Boolean {
        if (otherCardHas(personId, email)) return false
        if (recovery.isNotEmpty()) return info.recoveryEmail.trim().equals(recovery, ignoreCase = true)
        return lostInsert(email) && info.recoveryEmail.isBlank() && firstName.isNotBlank() && lastName.isNotBlank() &&
            info.givenName.trim().equals(firstName.trim(), ignoreCase = true) &&
            info.familyName.trim().equals(lastName.trim(), ignoreCase = true)
    }

    private sealed interface ResetCheck {
        data class Allowed(val info: WorkspaceUserInfo) : ResetCheck
        data class Refused(val outcome: WorkspaceCreateOutcome) : ResetCheck
    }

    /**
     * The account at [email] is the one a card may act on: on a verified domain (the list not empty), known to
     * Google under that very address, Google saying it is neither administrator nor delegated administrator.
     * Otherwise the outcome to return; a failed read is returned as Google's error. A 404 on an account the card got
     * at [cardAt], a moment ago, is « not yet », never « gone ». Only a GET is sent.
     */
    private suspend fun accountCheck(email: String, cardAt: Long): ResetCheck {
        fun refuse(reason: NotResettableReason) = ResetCheck.Refused(WorkspaceCreateOutcome.NotResettable(reason))
        val domains = verifiedDomains()
        if (domains.isEmpty()) return refuse(NotResettableReason.NO_DOMAINS)
        if (checkWorkspaceAddress(email, domains) != AddressCheck.OK) return refuse(NotResettableReason.DOMAIN)
        val got = within(followUpTimeoutMs) { directory.get(email) } ?: DirectoryResult.Failed(DirectoryError.NETWORK, 0)
        val info = when (got) {
            is DirectoryResult.Failed -> return when {
                got.error == DirectoryError.NOT_FOUND && recent(cardAt) -> refuse(NotResettableReason.NOT_YET)
                got.error == DirectoryError.NOT_FOUND -> refuse(NotResettableReason.GONE)
                else -> ResetCheck.Refused(WorkspaceCreateOutcome.Refused(got.error, got.status, null))
            }
            is DirectoryResult.Ok -> got.value
        }
        return when {
            info.isAdmin || info.isDelegatedAdmin -> refuse(NotResettableReason.ADMIN)
            !info.adminKnown -> refuse(NotResettableReason.ROLE_UNKNOWN)
            !info.primaryEmail.equals(email, ignoreCase = true) -> refuse(NotResettableReason.GONE)
            else -> ResetCheck.Allowed(info)
        }
    }

    /**
     * [accountCheck], and the account was never signed in to and must still change its password at the next sign-in:
     * only then may it get a new password.
     */
    private suspend fun resetCheck(email: String, cardAt: Long): ResetCheck {
        val check = accountCheck(email, cardAt)
        if (check !is ResetCheck.Allowed) return check
        return when {
            check.info.lastLoginMillis != 0L -> ResetCheck.Refused(WorkspaceCreateOutcome.NotResettable(NotResettableReason.SIGNED_IN))
            !check.info.mustChangePassword -> ResetCheck.Refused(WorkspaceCreateOutcome.NotResettable(NotResettableReason.PASSWORD_CHANGED))
            else -> check
        }
    }

    /** [accountCheck] for « Terminer », and no other card shows the address. A sign-in is no reason to refuse. */
    private suspend fun finishCheck(personId: String, email: String, cardAt: Long): ResetCheck {
        val domains = verifiedDomains()
        if (domains.isNotEmpty() && checkWorkspaceAddress(email, domains) == AddressCheck.OK && otherCardHas(personId, email)) {
            return ResetCheck.Refused(WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_OWNER))
        }
        return accountCheck(email, cardAt)
    }

    private companion object {
        /** How recent an unused account must be to be taken for the remains of this app's own lost answer. */
        const val RECENT_MS = 24L * 60 * 60 * 1000

        /** How long after its creation Google may still not know an account everywhere. */
        const val FRESH_MS = 10L * 60 * 1000

        /** The site relay alone may wait 60 s for its answer; the window must not spin longer than this. */
        const val MAIL_TIMEOUT_MS = 45_000L

        /** One call after the account; Google's own transport gives up after 15 s per connection and read. */
        const val FOLLOW_UP_TIMEOUT_MS = 20_000L

        /** All the groups together. */
        const val FOLLOW_UP_BUDGET_MS = 120_000L

        const val RETRY_DELAY_MS = 2_000L

        /** One card read or write. */
        const val CARD_TIMEOUT_MS = 20_000L

        /** A new password: above the transport's own 15 s + 15 s. */
        const val RESET_TIMEOUT_MS = 40_000L

        /** Errors every next call would meet too, whatever the group: no use going on. */
        val ACCOUNT_WIDE = setOf(DirectoryError.NO_CONSENT, DirectoryError.API_DISABLED)

        /** Errors a second try two seconds later would meet again. */
        val NO_SECOND_TRY = ACCOUNT_WIDE + DirectoryError.NOT_ADMIN
    }

    /** Reads the account and marks the card `DONE` once the person signed in and chose a password. */
    suspend fun refresh(person: OnboardingPerson): Boolean = once(person.id, false) {
        if (person.status != OnboardingStatus.ACTIVE) return@once false
        val account = latest(person)
        if (realInSimulation(account)) return@once false
        if (account.state != WorkspaceState.CREATED && account.state != WorkspaceState.MAIL_SENT) return@once false
        val email = account.email.trim()
        if (email.isEmpty()) return@once false
        val info = (within(followUpTimeoutMs) { directory.get(email) } as? DirectoryResult.Ok)?.value ?: return@once false
        if (!workspaceDone(info)) return@once false
        save(person.id, account.copy(state = WorkspaceState.DONE)) is WorkspaceWrite.Saved
    }
}
