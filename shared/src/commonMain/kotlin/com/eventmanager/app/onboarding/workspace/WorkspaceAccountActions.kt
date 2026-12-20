package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingStatus
import com.eventmanager.app.onboarding.WorkspaceAccount
import com.eventmanager.app.onboarding.WorkspaceState
import com.eventmanager.app.portal.PortalInputValidator
import com.eventmanager.app.onboarding.cleanGroupAddresses
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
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
     * [password] only when the mail was not sent, so the admin can pass it on. [followUp]: what the steps after the
     * account (groups, photo) did and what is left.
     */
    data class Done(val mailSent: Boolean, val password: String?, val followUp: WorkspaceFollowUp = WorkspaceFollowUp()) : WorkspaceCreateOutcome {
        override fun toString(): String = "Done(mailSent=$mailSent, password=${if (password == null) "null" else "***"}, followUp=$followUp)"
    }

    /** « Terminer »: what was left after a creation was tried again. No password is involved. */
    data class Finished(val followUp: WorkspaceFollowUp) : WorkspaceCreateOutcome

    /** Google refused; [suggestion] is the next free address when the address is taken. */
    data class Refused(val error: DirectoryError, val status: Int, val suggestion: String?) : WorkspaceCreateOutcome

    /** Google created the account, the card write failed; what is left could not be kept on the card. */
    data class CreatedNotSaved(val password: String, val followUp: WorkspaceFollowUp = WorkspaceFollowUp()) : WorkspaceCreateOutcome {
        override fun toString(): String = "CreatedNotSaved(password=***, followUp=$followUp)"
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
 * What a creation asks for on top of the account, all from the window or the card: [groups] the addresses of the
 * groups to join, [orgUnitPath] the unit ("" leaves Google's default), [phone] and [recoveryPhone] the card's
 * number ([phoneForDirectory], [recoveryPhoneOf]), [title] a function, [photo] whether the card has a photo to put
 * on the account.
 */
data class WorkspaceExtras(
    val groups: List<String> = emptyList(),
    val orgUnitPath: String = "",
    val phone: String = "",
    val recoveryPhone: String = "",
    val title: String = "",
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
 * [leftSaved]. [needsConsent]: Google asked for its consent again. [detailsDropped]: Google refused the card's phone
 * or function, the account was created without them.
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
 * puts the card's photo, and follows the first sign-in. The order is: Google, the card (`CREATED`, with everything
 * left to do), the mail, the card (`MAIL_SENT`), the groups, the photo, the card (what is still left). The account
 * insert is the only step that can refuse a creation: the password goes out before any step after it, and each of
 * those has a bounded time. One run per card at a time; nothing is logged. From the first call that changes
 * something at Google, a run goes to its end even if its caller is cancelled.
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
    /** The card's photo, read when the photo step comes. */
    private val photoOf: suspend (personId: String) -> WorkspacePhoto = { WorkspacePhoto.None },
    /** How long one call of a step after the account may take (the photo read included). */
    private val followUpTimeoutMs: Long = FOLLOW_UP_TIMEOUT_MS,
    /** How long all the groups together may take; the groups not reached are left to do. */
    private val followUpBudgetMs: Long = FOLLOW_UP_BUDGET_MS,
    /** The wait before a second try of a group or of the photo (a new account is not known everywhere at once). */
    private val retryDelayMs: Long = RETRY_DELAY_MS,
) {
    private val locks = mutableMapOf<String, Mutex>()

    /** What this instance last wrote for a card, so a stale card object cannot start a step twice or undo a write. */
    private val written = mutableMapOf<String, WorkspaceAccount>()

    private fun lockFor(personId: String): Mutex = synchronized(locks) { locks.getOrPut(personId) { Mutex() } }

    private fun stateOf(person: OnboardingPerson): WorkspaceState =
        synchronized(written) { written[person.id]?.state } ?: person.workspace.state

    /** The card's block as this instance last wrote it, else as the card shows it. */
    private fun latest(person: OnboardingPerson): WorkspaceAccount =
        synchronized(written) { written[person.id] } ?: person.workspace

    private suspend fun save(personId: String, account: WorkspaceAccount): Boolean {
        val ok = saveCard(personId, account)
        if (ok) synchronized(written) { written[personId] = account }
        return ok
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
     * Creates the account at [address] with [extras]. When Google says the address is taken, an account there that
     * this app may have made a moment ago (a lost answer) is reported as [WorkspaceCreateOutcome.AlreadyThere];
     * otherwise the next free address is suggested, searching from [suggestFrom] (the address the last suggestion
     * came from) after the number [suggestAfter]. When Google refuses the card's phone or function, the account is
     * created once more without them (a refused insert created nothing). [onStep] follows the run.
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
        if (stateOf(person) != WorkspaceState.NONE) return@once WorkspaceCreateOutcome.NotAllowed()
        val email = PortalInputValidator.cleanEmail(address) ?: return@once WorkspaceCreateOutcome.NotAllowed()
        val recovery = PortalInputValidator.cleanEmail(personalEmail).orEmpty()
        val password = newPassword()
        val user = NewWorkspaceUser(
            email, firstName.trim(), lastName.trim(), password, recovery,
            orgUnitPath = extras.orgUnitPath.trim(),
            phone = extras.phone.trim(),
            recoveryPhone = extras.recoveryPhone.trim(),
            title = extras.title.trim(),
        )
        val groups = cleanGroupAddresses(extras.groups)
        var refused: DirectoryResult.Failed? = null
        // Once the insert is sent, Google may have created the account: nothing cuts the run before the card
        // says so and the password has a way out (the mail, or the outcome).
        val done = withContext(NonCancellable) {
            onStep(WorkspaceStep.Account)
            var detailsDropped = false
            var inserted = directory.insert(user)
            if (inserted is DirectoryResult.Failed && inserted.status == 400 && user.hasCardDetails &&
                (inserted.error == DirectoryError.INVALID || inserted.error == DirectoryError.FAILED)
            ) {
                // A 400 created nothing: the details from the card must not cost the account.
                inserted = directory.insert(user.withoutCardDetails())
                detailsDropped = inserted is DirectoryResult.Ok
            }
            when (inserted) {
                is DirectoryResult.Failed -> {
                    refused = inserted
                    return@withContext null
                }
                is DirectoryResult.Ok -> Unit
            }
            val created = WorkspaceAccount(WorkspaceState.CREATED, email, now(), 0L, groups, extras.photo)
            if (!save(person.id, created)) {
                // The card does not know the account: no mail (the window shows the password), nothing kept to do.
                val followUp = followUps(person.id, created, email, groups, extras.photo, accountUsed = false, persist = false, onStep = onStep)
                return@withContext WorkspaceCreateOutcome.CreatedNotSaved(password, followUp.copy(detailsDropped = detailsDropped))
            }
            onStep(WorkspaceStep.Mail)
            val (current, mailed) = mailAndMark(person.id, created, recovery, password, mailText)
            val followUp = followUps(person.id, current, email, groups, extras.photo, accountUsed = false, persist = true, onStep = onStep)
                .copy(detailsDropped = detailsDropped)
            mailed.copy(followUp = followUp)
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
     * an account no card shows. The [groups] and the photo then follow as on a creation; the unit is not changed.
     */
    suspend fun attach(
        person: OnboardingPerson,
        address: String,
        personalEmail: String,
        groups: List<String> = emptyList(),
        photo: Boolean = false,
        onStep: (WorkspaceStep) -> Unit = {},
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
        val wanted = cleanGroupAddresses(groups)
        withContext(NonCancellable) {
            val attached = WorkspaceAccount(WorkspaceState.CREATED, email, at, 0L, wanted, photo)
            if (!save(person.id, attached)) return@withContext WorkspaceCreateOutcome.NotAllowed()
            onStep(WorkspaceStep.Mail)
            val (current, outcome) = resetAndMail(person.id, attached, recovery, mailText)
            // A refused reset leaves the steps after it to « Terminer »: they are on the card.
            if (outcome !is WorkspaceCreateOutcome.Done) return@withContext outcome
            val followUp = followUps(person.id, current, email, wanted, photo, accountUsed = false, persist = true, onStep = onStep)
            outcome.copy(followUp = followUp)
        }
    }

    /**
     * A new temporary password, mailed again; only in `CREATED` and `MAIL_SENT`, on an active card, and only when
     * [resetCheck] finds nothing against the account and the card's personal address is still the one Google got at
     * the creation (when Google holds one). No reset is sent otherwise. Without a personal address the new password
     * is returned, as on a creation. What is left to do on the card stays as it is.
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
            val account = latest(person).takeIf { it.email.trim().equals(email, ignoreCase = true) } ?: person.workspace
            withContext(NonCancellable) { resetAndMail(person.id, account, recovery, mailText).second }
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
            // The further of the two: another device may have marked the card « Compte actif » since this one wrote.
            val state = maxOf(stateOf(person), person.workspace.state)
            if (state == WorkspaceState.NONE) return@once WorkspaceCreateOutcome.NotAllowed()
            // Right after a creation the card on screen may not show the account yet: what this instance wrote does.
            val shown = person.workspace.takeIf { it.email.isNotBlank() } ?: latest(person)
            val email = shown.email.trim()
            if (email.isEmpty() || !shown.hasPending) return@once WorkspaceCreateOutcome.NotAllowed()
            val info = when (val check = finishCheck(person.id, email)) {
                is ResetCheck.Refused -> return@once check.outcome
                is ResetCheck.Allowed -> check.info
            }
            withContext(NonCancellable) {
                // Never another address than the one checked: what this instance wrote only when it is that account.
                val mine = latest(person).takeIf { it.email.trim().equals(email, ignoreCase = true) } ?: shown
                val base = mine.copy(state = state, pendingGroups = shown.pendingGroups, pendingPhoto = shown.pendingPhoto)
                val followUp = followUps(
                    person.id, base, email, shown.pendingGroups, shown.pendingPhoto,
                    accountUsed = info.lastLoginMillis != 0L, persist = true, onStep = onStep,
                )
                WorkspaceCreateOutcome.Finished(followUp)
            }
        }

    /** Sets a new temporary password on [account]'s address, then mails it ([mailAndMark]). */
    private suspend fun resetAndMail(
        personId: String,
        account: WorkspaceAccount,
        recovery: String,
        mailText: (String) -> String,
    ): Pair<WorkspaceAccount, WorkspaceCreateOutcome> {
        val password = newPassword()
        when (val reset = directory.resetPassword(account.email.trim(), password)) {
            is DirectoryResult.Failed -> return account to WorkspaceCreateOutcome.Refused(reset.error, reset.status, null)
            is DirectoryResult.Ok -> Unit
        }
        return mailAndMark(personId, account, recovery, password, mailText)
    }

    /**
     * Mails [password] to [recovery] and marks the card `MAIL_SENT`; without a mail, the password is returned. The
     * first value is what the card should now say.
     */
    private suspend fun mailAndMark(
        personId: String,
        account: WorkspaceAccount,
        recovery: String,
        password: String,
        mailText: (String) -> String,
    ): Pair<WorkspaceAccount, WorkspaceCreateOutcome.Done> {
        val sent = recovery.isNotEmpty() && try {
            withTimeoutOrNull(mailTimeoutMs) { sendMail(recovery, mailText(password)) } == true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (!sent) return account to WorkspaceCreateOutcome.Done(mailSent = false, password = password)
        val mailed = account.copy(state = WorkspaceState.MAIL_SENT, mailAt = now())
        save(personId, mailed)
        return mailed to WorkspaceCreateOutcome.Done(mailSent = true, password = null)
    }

    /**
     * The steps after the account, on [email]: [groups], then the photo when [photo]. Each call has
     * [followUpTimeoutMs] and one more try when Google may only be late; the groups together have
     * [followUpBudgetMs]. A refused consent or administrator right stops the groups at once (the next ones would be
     * refused the same way). With [persist], what is left is written on the card when it changed. Never throws.
     */
    private suspend fun followUps(
        personId: String,
        account: WorkspaceAccount,
        email: String,
        groups: List<String>,
        photo: Boolean,
        accountUsed: Boolean,
        persist: Boolean,
        onStep: (WorkspaceStep) -> Unit,
    ): WorkspaceFollowUp {
        val added = mutableListOf<String>()
        val gone = mutableListOf<String>()
        var needsConsent = false
        if (groups.isNotEmpty()) {
            withTimeoutOrNull(followUpBudgetMs) {
                for ((index, group) in groups.withIndex()) {
                    onStep(WorkspaceStep.Groups(index, groups.size))
                    when (val result = addMember(group, email)) {
                        MemberResult.Added -> added += group
                        MemberResult.Gone -> gone += group
                        is MemberResult.Failed -> if (result.error in STOPPING) {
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
            onStep(WorkspaceStep.Photo)
            val (outcome, consent) = if (accountUsed) PhotoOutcome.SIGNED_IN to false else putPhoto(personId, email)
            photoOutcome = outcome
            if (consent) needsConsent = true
        }
        val photoLeft = photoOutcome == PhotoOutcome.LEFT
        var leftSaved = !persist && left.isEmpty() && !photoLeft
        if (persist) {
            val updated = account.copy(pendingGroups = left, pendingPhoto = photoLeft)
            leftSaved = updated == account || save(personId, updated)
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
            result = bounded(MemberResult.Failed(DirectoryError.NETWORK, 0)) { directory.addMember(group, email) }
            val failed = result as? MemberResult.Failed ?: return result
            if (failed.error in STOPPING) return result
        }
        return result
    }

    /**
     * Reads the card's photo and puts it on [email]; a photo Google cannot take is dropped, a failure is left. The
     * second value is true when Google asked for its consent again.
     */
    private suspend fun putPhoto(personId: String, email: String): Pair<PhotoOutcome, Boolean> {
        val image = when (val read = bounded(WorkspacePhoto.Unreadable) { photoOf(personId) }) {
            WorkspacePhoto.None -> return PhotoOutcome.NONE to false
            WorkspacePhoto.Unreadable -> return PhotoOutcome.LEFT to false
            is WorkspacePhoto.Image -> read.bytes
        }
        repeat(2) { attempt ->
            if (attempt > 0) delay(retryDelayMs)
            val result = bounded<DirectoryResult<Unit>>(DirectoryResult.Failed(DirectoryError.NETWORK, 0)) { directory.setPhoto(email, image) }
            when {
                result is DirectoryResult.Ok -> return PhotoOutcome.ADDED to false
                result is DirectoryResult.Failed && result.error == DirectoryError.INVALID -> return PhotoOutcome.DROPPED to false
                result is DirectoryResult.Failed && result.error in STOPPING ->
                    return PhotoOutcome.LEFT to (result.error == DirectoryError.NO_CONSENT)
            }
        }
        return PhotoOutcome.LEFT to false
    }

    /** [block] within [followUpTimeoutMs]; [fallback] when it takes longer or throws. */
    private suspend fun <T> bounded(fallback: T, block: suspend () -> T): T = try {
        withTimeoutOrNull(followUpTimeoutMs) { block() } ?: fallback
    } catch (e: CancellationException) {
        // The run's own budget ran out (the groups' timeout): let it stop the loop.
        throw e
    } catch (e: Exception) {
        fallback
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
     * The account at [email] is the one a card may act on: on a verified domain (the list not empty), known to
     * Google under that very address, neither administrator nor delegated administrator. Otherwise the outcome to
     * return; a failed read is returned as Google's error. Only a GET is sent.
     */
    private suspend fun accountCheck(email: String): ResetCheck {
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
            else -> ResetCheck.Allowed(info)
        }
    }

    /** [accountCheck], and the account was never signed in to: only then may it get a new password. */
    private suspend fun resetCheck(email: String): ResetCheck {
        val check = accountCheck(email)
        if (check is ResetCheck.Allowed && check.info.lastLoginMillis != 0L) {
            return ResetCheck.Refused(WorkspaceCreateOutcome.NotResettable(NotResettableReason.SIGNED_IN))
        }
        return check
    }

    /** [accountCheck] for « Terminer », and no other card shows the address. A sign-in is no reason to refuse. */
    private suspend fun finishCheck(personId: String, email: String): ResetCheck {
        val domains = verifiedDomains()
        if (domains.isNotEmpty() && checkWorkspaceAddress(email, domains) == AddressCheck.OK && otherCardHas(personId, email)) {
            return ResetCheck.Refused(WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_OWNER))
        }
        return accountCheck(email)
    }

    private companion object {
        /** How recent an unused account must be to be taken for the remains of this app's own lost answer. */
        const val RECENT_MS = 24L * 60 * 60 * 1000

        /** The site relay alone may wait 60 s for its answer; the window must not spin longer than this. */
        const val MAIL_TIMEOUT_MS = 45_000L

        /** One call after the account; Google's own transport gives up after 15 s per connection and read. */
        const val FOLLOW_UP_TIMEOUT_MS = 20_000L

        /** All the groups together. */
        const val FOLLOW_UP_BUDGET_MS = 120_000L

        const val RETRY_DELAY_MS = 2_000L

        /** Errors the next call would meet too: no use trying again or going on. */
        val STOPPING = setOf(DirectoryError.NO_CONSENT, DirectoryError.NOT_ADMIN, DirectoryError.API_DISABLED)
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
        save(person.id, latest(person).copy(state = WorkspaceState.DONE))
    }
}
