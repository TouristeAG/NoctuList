package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.workspace.DIRECTORY_USERS_URL
import com.eventmanager.app.onboarding.workspace.DirectoryError
import com.eventmanager.app.onboarding.workspace.NotAllowedReason
import com.eventmanager.app.onboarding.workspace.NotResettableReason
import com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions
import com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome
import com.eventmanager.app.onboarding.workspace.WorkspaceDirectory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WorkspaceAccountActionsTest {
    private val log = mutableListOf<String>()
    private val saved = mutableListOf<WorkspaceAccount>()
    private val http = FakeWorkspaceHttp()
    private var saveOk = true
    private var mailOk = true
    private var clock = 100L
    private var gate: CompletableDeferred<Unit>? = null
    private var domains = listOf("x.org")
    private var onSend: (suspend (method: String) -> Unit)? = null
    private var mailHangs = false

    /** The card as the server holds it, read before a creation. */
    private var serverCard: ServerCard = ServerCard.Found(active = true, workspace = WorkspaceAccount())

    /** What the server holds when a card write must be refused (another device came first). */
    private var storedElsewhere: WorkspaceAccount? = null

    /** Addresses another card of the organisation already shows. */
    private val otherCards = mutableSetOf<String>()

    /** The simulated Workspace acts here ([simActions]). */
    private fun actionsFor(simulated: Boolean) = WorkspaceAccountActions(
        simulated = simulated,
        directory = WorkspaceDirectory { method, url, body ->
            log += "http $method"
            gate?.await()
            onSend?.invoke(method)
            http.send(method, url, body)
        },
        saveCard = { _, ws ->
            log += "card ${ws.state}"
            saved += ws
            val other = storedElsewhere
            when {
                other != null -> WorkspaceWrite.Conflict(other)
                saveOk -> WorkspaceWrite.Saved(ws)
                else -> WorkspaceWrite.Failed
            }
        },
        readCard = { serverCard },
        sendMail = { to, text ->
            if (mailHangs) awaitCancellation()
            log += "mail $to $text"
            mailOk
        },
        newPassword = { "Pw-1" },
        now = { clock++ },
        verifiedDomains = { domains },
        otherCardHas = { personId, address -> personId != "p1" || address.lowercase() in otherCards },
        mailTimeoutMs = 200L,
    )

    private val actions = actionsFor(simulated = false)
    private val simActions = actionsFor(simulated = true)

    private fun person(ws: WorkspaceAccount = WorkspaceAccount(), status: OnboardingStatus = OnboardingStatus.ACTIVE) = OnboardingPerson(
        id = "p1", status = status, columnId = "c", order = 1.0, seen = true, createdAt = 1L,
        archivedAt = 0L, lastModified = 1L, source = OnboardingSource(OnboardingSourceKind.MANUAL), fields = emptyMap(),
        edited = emptySet(), checks = emptyMap(), note = "", workspace = ws,
    )

    private suspend fun create(p: OnboardingPerson = person(), personal: String = "lea@gmail.com") =
        actions.create(p, "Léa", "Martin", "lea.martin@x.org", personal) { "text $it" }

    @Test
    fun createGoesGoogleCardMailCard() = runBlocking {
        assertEquals(WorkspaceCreateOutcome.Done(true, null), create())
        assertEquals(listOf("http POST", "card CREATED", "mail lea@gmail.com text Pw-1", "card MAIL_SENT"), log)
        assertEquals(WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", 100L, 0L), saved[0])
        assertEquals(WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 100L, 101L), saved[1])
    }

    @Test
    fun aFailedMailReturnsThePasswordAndStaysCreated() = runBlocking {
        mailOk = false
        assertEquals(WorkspaceCreateOutcome.Done(false, "Pw-1"), create())
        assertEquals(listOf(WorkspaceState.CREATED), saved.map { it.state })
    }

    @Test
    fun noValidPersonalMailCreatesAndReturnsThePassword() = runBlocking {
        assertEquals(WorkspaceCreateOutcome.Done(false, "Pw-1"), create(personal = "not a mail"))
        assertTrue(log.none { it.startsWith("mail") })
        assertEquals(listOf(WorkspaceState.CREATED), saved.map { it.state })
        assertFalse("recoveryEmail" in http.calls.single().body!!)
    }

    private val taken = googleError(409, "Entity already exists.", "duplicate")

    @Test
    fun aTakenAddressSuggestsTheNextAndWritesNothing() = runBlocking {
        http.replies[DIRECTORY_USERS_URL] = taken
        http.replies[leaUrl] = account(login = "2025-03-01T10:00:00.000Z", creation = "2025-02-01T10:00:00.000Z")
        http.replies["$DIRECTORY_USERS_URL/lea.martin2%40x.org"] = NOT_FOUND_REPLY
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, "lea.martin2@x.org"), create())
        assertTrue(saved.isEmpty())
        assertTrue(log.none { it.startsWith("mail") })
    }

    private val nowMillis = java.time.Instant.parse("2026-12-20T10:00:00Z").toEpochMilli()

    @Test
    fun anUnusedAccountFromALostAnswerIsAlreadyThere() = runBlocking {
        clock = nowMillis
        http.replies[DIRECTORY_USERS_URL] = taken
        http.replies[leaUrl] = account(creation = "2026-12-20T09:59:00.000Z", recovery = " Lea@Gmail.com ")
        assertEquals(WorkspaceCreateOutcome.AlreadyThere("lea.martin@x.org"), create())
        assertEquals(listOf("POST", "GET"), http.calls.map { it.method })
        assertTrue(saved.isEmpty())
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun aTakenAccountThatServedOrIsOldOrAdminGetsASuggestion() = runBlocking {
        clock = nowMillis
        http.replies[DIRECTORY_USERS_URL] = taken
        http.replies["$DIRECTORY_USERS_URL/lea.martin2%40x.org"] = NOT_FOUND_REPLY
        for (reply in listOf(
            account(creation = "2026-12-19T09:59:00.000Z", recovery = "lea@gmail.com"),
            account(creation = "2026-12-20T09:00:00.000Z", login = "2026-12-20T09:30:00.000Z", recovery = "lea@gmail.com"),
            account(creation = "2026-12-20T09:00:00.000Z", admin = true, recovery = "lea@gmail.com"),
            account(creation = "2026-12-20T09:00:00.000Z", delegated = null, recovery = "lea@gmail.com"),
            account(creation = "2026-12-20T09:00:00.000Z", primary = "lea@x.org", recovery = "lea@gmail.com"),
            // Fresh and unused, but made for someone else: Google holds another personal address.
            account(creation = "2026-12-20T09:00:00.000Z", recovery = "boss@gmail.com"),
        )) {
            http.replies[leaUrl] = reply
            assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, "lea.martin2@x.org"), create(), reply.body)
        }
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aFreshAccountAnotherCardShowsIsNeverAlreadyThere() = runBlocking {
        clock = nowMillis
        otherCards += "lea.martin@x.org"
        http.replies[DIRECTORY_USERS_URL] = taken
        http.replies[leaUrl] = account(creation = "2026-12-20T09:59:00.000Z", recovery = "lea@gmail.com")
        http.replies["$DIRECTORY_USERS_URL/lea.martin2%40x.org"] = NOT_FOUND_REPLY
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, "lea.martin2@x.org"), create())
        assertTrue(saved.isEmpty())
    }

    @Test
    fun theSuggestionSearchStartsAfterTheRefusedOne() = runBlocking {
        // lea.martin2 was suggested (404 to users.get) but is a group: users.insert answers 409.
        http.replies[DIRECTORY_USERS_URL] = taken
        http.default = NOT_FOUND_REPLY
        val outcome = actions.create(person(), "Léa", "Martin", "lea.martin2@x.org", "lea@gmail.com", suggestFrom = "lea.martin@x.org", suggestAfter = 2) { it }
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, "lea.martin3@x.org"), outcome)
    }

    @Test
    fun aCreationRunsToTheCardEvenWhenTheCallerIsCancelled() = runBlocking {
        var caller: Job? = null
        onSend = { method ->
            if (method == "POST") {
                caller?.cancel()
                yield()
            }
        }
        val job = launch { create() }
        caller = job
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, http.calls.count { it.method == "POST" })
        // Google created it: the card says so, and the password went out.
        assertEquals(listOf(WorkspaceState.CREATED, WorkspaceState.MAIL_SENT), saved.map { it.state })
        assertTrue(log.any { it == "mail lea@gmail.com text Pw-1" })
    }

    @Test
    fun attachingAnUnusedAccountWritesTheCardThenMailsANewPassword() = runBlocking {
        clock = nowMillis
        http.replies[leaUrl] = account(creation = "2026-12-20T09:00:00.000Z", recovery = "LEA@gmail.com")
        assertEquals(WorkspaceCreateOutcome.Done(true, null), actions.attach(person(), "lea.martin@x.org", "lea@gmail.com") { "again $it" })
        assertEquals(listOf("http GET", "card CREATED", "http PUT", "mail lea@gmail.com again Pw-1", "card MAIL_SENT"), log)
        assertEquals(WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", nowMillis, 0L), saved[0])
        assertEquals(WorkspaceState.MAIL_SENT, saved[1].state)
        // The card is now taken: no second attach, no create.
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), actions.attach(person(), "lea.martin@x.org", "lea@gmail.com") { it })
        assertEquals(1, http.calls.count { it.method == "PUT" })
    }

    @Test
    fun attachingAnAccountNotMadeForThisCardResetsNothing() = runBlocking {
        clock = nowMillis
        val otherOwner = WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_OWNER)
        // Google holds no personal address, or another one than the card's: someone else's fresh account.
        for (recovery in listOf(null, "", "boss@gmail.com")) {
            http.replies[leaUrl] = account(creation = "2026-12-20T09:00:00.000Z", recovery = recovery)
            assertEquals(otherOwner, actions.attach(person(), "lea.martin@x.org", "lea@gmail.com") { it }, recovery)
        }
        // A card without a personal address can never prove the account is its own.
        http.replies[leaUrl] = account(creation = "2026-12-20T09:00:00.000Z", recovery = "lea@gmail.com")
        assertEquals(otherOwner, actions.attach(person(), "lea.martin@x.org", "") { it })
        // Another card (a namesake) already shows this address.
        otherCards += "lea.martin@x.org"
        assertEquals(otherOwner, actions.attach(person(), "Lea.Martin@x.org", "lea@gmail.com") { it })
        noReset()
    }

    @Test
    fun attachingIsGuardedLikeAResend() = runBlocking {
        clock = nowMillis
        val cases = listOf(
            account(creation = "2026-12-20T09:00:00.000Z", login = "2026-12-20T09:30:00.000Z") to
                WorkspaceCreateOutcome.NotResettable(NotResettableReason.SIGNED_IN),
            account(creation = "2026-12-20T09:00:00.000Z", admin = true) to WorkspaceCreateOutcome.NotResettable(NotResettableReason.ADMIN),
            account(creation = "2026-12-20T09:00:00.000Z", primary = "boss@x.org") to WorkspaceCreateOutcome.NotResettable(NotResettableReason.GONE),
            NOT_FOUND_REPLY to WorkspaceCreateOutcome.NotResettable(NotResettableReason.GONE),
            // Older than a day: not the remains of a lost answer.
            account(creation = "2026-12-01T09:00:00.000Z") to WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, null),
        )
        for ((reply, expected) in cases) {
            http.replies[leaUrl] = HttpReply(reply.status, reply.body.replace("}", ",\"recoveryEmail\":\"lea@gmail.com\"}"))
            assertEquals(expected, actions.attach(person(), "lea.martin@x.org", "lea@gmail.com") { it }, reply.body)
        }
        assertEquals(
            WorkspaceCreateOutcome.NotResettable(NotResettableReason.DOMAIN),
            actions.attach(person(), "lea.martin@other.org", "lea@gmail.com") { it },
        )
        domains = emptyList()
        assertEquals(
            WorkspaceCreateOutcome.NotResettable(NotResettableReason.NO_DOMAINS),
            actions.attach(person(), "lea.martin@x.org", "lea@gmail.com") { it },
        )
        noReset()
        assertEquals(
            WorkspaceCreateOutcome.NotAllowed(),
            actions.attach(person(created), "lea.martin@x.org", "lea@gmail.com") { it },
        )
    }

    @Test
    fun aFailedCardWriteOnAttachResetsNothing() = runBlocking {
        clock = nowMillis
        saveOk = false
        http.replies[leaUrl] = account(creation = "2026-12-20T09:00:00.000Z", recovery = "lea@gmail.com")
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), actions.attach(person(), "lea.martin@x.org", "lea@gmail.com") { it })
        assertTrue(http.calls.none { it.method == "PUT" })
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun anyRefusalWritesAndSendsNothing() = runBlocking {
        http.default = googleError(403, "Not Authorized to access this resource/api", "forbidden")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.NOT_ADMIN, 403, null), create())
        assertEquals(listOf("http POST"), log)
    }

    @Test
    fun aFailedCardWriteIsCreatedNotSaved() = runBlocking {
        saveOk = false
        val outcome = create()
        assertEquals(WorkspaceCreateOutcome.CreatedNotSaved("Pw-1"), outcome)
        assertTrue(log.none { it.startsWith("mail") })
        assertFalse("Pw-1" in outcome.toString())
        assertFalse("Pw-1" in WorkspaceCreateOutcome.Done(false, "Pw-1").toString())
    }

    @Test
    fun twoCreatesAtOnceInsertOnce() = runBlocking {
        val open = CompletableDeferred<Unit>()
        gate = open
        val first = async { create() }
        yield()
        val second = async { create() }
        assertEquals(WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.BUSY), second.await())
        open.complete(Unit)
        assertEquals(WorkspaceCreateOutcome.Done(true, null), first.await())
        // A later press with the same stale card does not create again either.
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), create())
        assertEquals(1, http.calls.count { it.method == "POST" })
    }

    private val leaUrl = "$DIRECTORY_USERS_URL/lea.martin%40x.org"
    private val created = WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", 5L, 0L)

    /** An account as `users.get` returns it with the fields the actions ask for. */
    private fun account(
        primary: String = "lea.martin@x.org",
        login: String? = "1970-01-01T00:00:00.000Z",
        admin: Boolean? = false,
        delegated: Boolean? = false,
        creation: String = "2026-12-20T09:00:00.000Z",
        recovery: String? = null,
        mustChange: Boolean = true,
        given: String = "Léa",
        family: String = "Martin",
    ): HttpReply {
        val parts = mutableListOf("\"kind\":\"admin#directory#user\"", "\"primaryEmail\":\"$primary\"", "\"creationTime\":\"$creation\"")
        if (login != null) parts += "\"lastLoginTime\":\"$login\""
        if (admin != null) parts += "\"isAdmin\":$admin"
        if (delegated != null) parts += "\"isDelegatedAdmin\":$delegated"
        if (recovery != null) parts += "\"recoveryEmail\":\"$recovery\""
        parts += "\"changePasswordAtNextLogin\":$mustChange"
        parts += "\"name\":{\"givenName\":\"$given\",\"familyName\":\"$family\"}"
        return HttpReply(200, parts.joinToString(",", "{", "}"))
    }

    private suspend fun resend(
        ws: WorkspaceAccount = created,
        status: OnboardingStatus = OnboardingStatus.ACTIVE,
        personal: String = "lea@gmail.com",
    ) = actions.resend(person(ws, status), personal) { "again $it" }

    private fun noReset() {
        assertTrue(http.calls.none { it.method == "PUT" }, "a password reset was sent")
        assertTrue(saved.isEmpty())
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun resendOnlyInCreatedOrMailSent() = runBlocking {
        http.replies[leaUrl] = account(recovery = "lea@gmail.com")
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), resend(created.copy(state = WorkspaceState.DONE)))
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), resend(WorkspaceAccount()))
        assertTrue(http.calls.isEmpty())
        assertEquals(WorkspaceCreateOutcome.Done(true, null), resend())
        assertEquals(listOf("GET", "PUT"), http.calls.map { it.method })
        assertTrue(http.calls[0].url.startsWith("$leaUrl?fields="))
        assertEquals(leaUrl, http.calls[1].url)
        assertEquals(listOf("http GET", "http PUT", "mail lea@gmail.com again Pw-1", "card MAIL_SENT"), log)
        assertEquals(WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 5L, 100L), saved.single())
    }

    @Test
    fun resendRefusesWhenTheCardsPersonalAddressChanged() = runBlocking {
        http.replies[leaUrl] = account(recovery = "lea@gmail.com")
        val changed = WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_ADDRESS)
        assertEquals(changed, resend(personal = "someone@gmail.com"))
        // The address was removed from the card since the creation.
        assertEquals(changed, resend(personal = ""))
        noReset()
        // The same address, written otherwise, is the same address.
        assertEquals(WorkspaceCreateOutcome.Done(true, null), resend(personal = " Lea@Gmail.com "))
        assertEquals(1, http.calls.count { it.method == "PUT" })
    }

    @Test
    fun resendWithoutAPersonalAddressShowsTheNewPassword() = runBlocking {
        // Created without a personal address: Google holds none either.
        http.replies[leaUrl] = account()
        assertEquals(WorkspaceCreateOutcome.Done(false, "Pw-1", withheld = true), resend(personal = ""))
        assertEquals(listOf("GET", "PUT"), http.calls.map { it.method })
        assertTrue(log.none { it.startsWith("mail") })
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aMailThatNeverAnswersShowsThePassword() = runBlocking {
        mailHangs = true
        assertEquals(WorkspaceCreateOutcome.Done(false, "Pw-1"), create())
        assertEquals(listOf(WorkspaceState.CREATED), saved.map { it.state })
    }

    @Test
    fun resendRefusesAnAccountThatSignedIn() = runBlocking {
        http.replies[leaUrl] = account(login = "2026-12-19T08:00:00.000Z")
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.SIGNED_IN), resend())
        noReset()
        // No readable login time is not taken for "never signed in".
        http.replies[leaUrl] = account(login = null)
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.SIGNED_IN), resend())
        http.replies[leaUrl] = account(login = "yesterday")
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.SIGNED_IN), resend())
        noReset()
    }

    @Test
    fun resendRefusesAnAdministrator() = runBlocking {
        for (reply in listOf(account(admin = true), account(delegated = true), account(admin = true, delegated = null))) {
            http.replies[leaUrl] = reply
            assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.ADMIN), resend())
        }
        // An administrator who never signed in is still an administrator.
        http.replies[leaUrl] = account(admin = true, login = "2026-12-19T08:00:00.000Z")
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.ADMIN), resend())
        noReset()
    }

    @Test
    fun resendRefusesAnAddressOffTheVerifiedDomainsWithoutAsking() = runBlocking {
        assertEquals(
            WorkspaceCreateOutcome.NotResettable(NotResettableReason.DOMAIN),
            resend(created.copy(email = "boss@other.org")),
        )
        assertEquals(
            WorkspaceCreateOutcome.NotResettable(NotResettableReason.DOMAIN),
            resend(created.copy(email = "boss@x.org.evil.org")),
        )
        assertTrue(http.calls.isEmpty())
        noReset()
    }

    @Test
    fun resendRefusesEverythingWhileNoDomainIsKnown() = runBlocking {
        domains = emptyList()
        http.replies[leaUrl] = account()
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.NO_DOMAINS), resend())
        assertTrue(http.calls.isEmpty())
        noReset()
    }

    @Test
    fun resendRefusesAGoneAccountOrAnAlias() = runBlocking {
        // Long after the creation: Google is not just late.
        clock = nowMillis
        http.replies[leaUrl] = NOT_FOUND_REPLY
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.GONE), resend())
        // The card's address now leads to another account (an alias after a rename, a group's member...).
        http.replies[leaUrl] = account(primary = "president@x.org")
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.GONE), resend())
        noReset()
    }

    @Test
    fun aFailedReadRefusesWithGooglesError() = runBlocking {
        http.replies[leaUrl] = HttpReply(0, "")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null), resend())
        http.replies[leaUrl] = HttpReply(200, "not json")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.FAILED, 200, null), resend())
        assertEquals(listOf("GET", "GET"), http.calls.map { it.method })
        noReset()
    }

    @Test
    fun aCardThatIsNotActiveIsLeftAlone() = runBlocking {
        // An account that would otherwise move the card to DONE.
        http.default = HttpReply(200, "{\"lastLoginTime\":\"2026-12-01T10:00:00.000Z\",\"changePasswordAtNextLogin\":false}")
        for (status in listOf(OnboardingStatus.ARCHIVED, OnboardingStatus.DELETED)) {
            assertEquals(WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD), resend(status = status))
            assertFalse(actions.refresh(person(created, status)))
            assertEquals(WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD), actions.create(person(status = status), "Léa", "Martin", "lea.martin@x.org", "lea@gmail.com") { it })
        }
        assertTrue(http.calls.isEmpty())
        assertTrue(saved.isEmpty())
    }

    @Test
    fun refreshWritesDoneOnce() = runBlocking {
        val ws = WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 5L, 6L)
        http.default = HttpReply(200, "{\"lastLoginTime\":\"1970-01-01T00:00:00.000Z\",\"changePasswordAtNextLogin\":true}")
        assertFalse(actions.refresh(person(ws)))
        http.default = HttpReply(200, "{\"lastLoginTime\":\"2026-12-01T10:00:00.000Z\",\"changePasswordAtNextLogin\":false}")
        assertTrue(actions.refresh(person(ws)))
        assertEquals(listOf(ws.copy(state = WorkspaceState.DONE)), saved)
        assertFalse(actions.refresh(person(ws)))
        assertFalse(actions.refresh(person(ws.copy(state = WorkspaceState.DONE))))
        assertEquals(1, saved.size)
    }

    // region Two devices, the server's card (I1)

    @Test
    fun aCardTheServerShowsWithAnAccountCreatesNothing() = runBlocking {
        // Another device created l.martin@ a moment ago; this device's snapshot does not show it yet.
        serverCard = ServerCard.Found(active = true, workspace = WorkspaceAccount(WorkspaceState.CREATED, "l.martin@x.org", 50L, 0L))
        assertEquals(WorkspaceCreateOutcome.CardTaken("l.martin@x.org"), create())
        // The same stale card later: this device now knows, still nothing goes to Google.
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), create())
        assertTrue(http.calls.isEmpty())
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aCardTheServerCannotGiveCreatesNothing() = runBlocking {
        serverCard = ServerCard.Unreadable
        assertEquals(WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.OFFLINE), create())
        serverCard = ServerCard.Gone
        assertEquals(WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD), create())
        serverCard = ServerCard.Found(active = false, workspace = WorkspaceAccount())
        assertEquals(WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD), create())
        assertTrue(http.calls.isEmpty())
    }

    @Test
    fun anotherDeviceFirstAfterTheInsertStillGivesThePasswordAndBothAddresses() = runBlocking {
        // Between this device's read and its write, another one gave the card l.martin@.
        storedElsewhere = WorkspaceAccount(WorkspaceState.CREATED, "l.martin@x.org", 50L, 0L)
        val outcome = create()
        assertEquals(WorkspaceCreateOutcome.CreatedConflict("Pw-1", "lea.martin@x.org", "l.martin@x.org"), outcome)
        assertFalse("Pw-1" in outcome.toString())
        // No mail for an account no card shows, and nothing more done for it.
        assertTrue(log.none { it.startsWith("mail") })
        assertEquals(1, saved.size)
        assertEquals(listOf("POST"), http.calls.map { it.method })
    }

    @Test
    fun anotherDeviceThatTiedThisVeryAccountKeepsIt() = runBlocking {
        storedElsewhere = WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", 50L, 0L)
        assertEquals(WorkspaceCreateOutcome.CardTaken("lea.martin@x.org"), create())
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun attachingChecksTheServerCardAndNeverResetsWhenAnotherDeviceCameFirst() = runBlocking {
        clock = nowMillis
        http.replies[leaUrl] = account(creation = "2026-12-20T09:00:00.000Z", recovery = "lea@gmail.com")
        serverCard = ServerCard.Found(active = true, workspace = WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", 50L, 0L))
        assertEquals(WorkspaceCreateOutcome.CardTaken("lea.martin@x.org"), actions.attach(person(), "lea.martin@x.org", "lea@gmail.com") { it })
        noReset()
        // The read said free, the write found another device's account: still no reset.
        serverCard = ServerCard.Found(active = true, workspace = WorkspaceAccount())
        storedElsewhere = WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", 50L, 0L)
        val fresh = WorkspaceAccountActionsTest()
        fresh.serverCard = serverCard
        fresh.storedElsewhere = storedElsewhere
        fresh.clock = nowMillis
        fresh.http.replies[fresh.leaUrl] = http.replies[leaUrl]!!
        assertEquals(WorkspaceCreateOutcome.CardTaken("lea.martin@x.org"), fresh.actions.attach(fresh.person(), "lea.martin@x.org", "lea@gmail.com") { it })
        assertTrue(fresh.http.calls.none { it.method == "PUT" })
    }

    // endregion

    // region Before Google (I10, M1)

    @Test
    fun noVerifiedDomainOrAnAddressOffThemCreatesNothing() = runBlocking {
        domains = emptyList()
        assertEquals(WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.NO_DOMAINS), create())
        domains = listOf("x.org")
        val off = actions.create(person(), "Léa", "Martin", "lea.martin@other.org", "lea@gmail.com") { it }
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.DOMAIN, 0, null), off)
        assertTrue(http.calls.isEmpty())
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aNameGoogleCannotTakeCreatesNothing() = runBlocking {
        for ((first, last) in listOf("" to "Martin", "Léa" to " ", "L".repeat(61) to "Martin", "Léa" to "M".repeat(61))) {
            assertEquals(
                WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.NAMES),
                actions.create(person(), first, last, "lea.martin@x.org", "lea@gmail.com") { it },
            )
        }
        assertTrue(http.calls.isEmpty())
        assertEquals(
            WorkspaceCreateOutcome.Done(true, null),
            actions.create(person(), "L".repeat(60), "Martin", "lea.martin@x.org", "lea@gmail.com") { it },
        )
    }

    // endregion

    // region A lost answer without a personal address (I2)

    @Test
    fun aLostAnswerOnACardWithoutAPersonalAddressIsFoundByTheName() = runBlocking {
        clock = nowMillis
        // This device sent the insert and got no answer: Google may have created the account all the same.
        http.replies[DIRECTORY_USERS_URL] = HttpReply(0, "")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null), create(personal = ""))
        http.replies[DIRECTORY_USERS_URL] = taken
        http.replies[leaUrl] = account(creation = "2026-12-20T09:59:00.000Z", given = "léa", family = "MARTIN")
        assertEquals(WorkspaceCreateOutcome.AlreadyThere("lea.martin@x.org"), create(personal = ""))
        // Tied by the name too, and its new password is shown, never mailed.
        val attached = actions.attach(person(), "lea.martin@x.org", "", firstName = "Léa", lastName = "Martin") { it }
        assertEquals(WorkspaceCreateOutcome.Done(false, "Pw-1"), attached)
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun aFreshUnusedAccountThatCannotBeTiedGetsNoSuggestion() = runBlocking {
        clock = nowMillis
        http.replies[DIRECTORY_USERS_URL] = taken
        http.default = NOT_FOUND_REPLY
        val unclear = WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, null, recentUnused = true)
        // Another name: perhaps someone else's, perhaps this card's earlier try under its old name. No lea.martin2@.
        http.replies[leaUrl] = account(creation = "2026-12-20T09:59:00.000Z", given = "Lea", family = "Martini")
        assertEquals(unclear, create(personal = ""))
        // The card has a personal address but Google shows none: Google may hide it, so the same.
        http.replies[leaUrl] = account(creation = "2026-12-20T09:59:00.000Z")
        assertEquals(unclear, create())
        assertTrue(http.calls.none { it.url.startsWith("$DIRECTORY_USERS_URL/lea.martin2") })
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aNameMatchAloneIsNotEnoughForAnAddressThisDeviceNeverLostAnAnswerFor() = runBlocking {
        clock = nowMillis
        http.replies[DIRECTORY_USERS_URL] = taken
        http.default = NOT_FOUND_REPLY
        // Same name, never used, made a minute ago, no personal address: could be anyone's namesake.
        http.replies[leaUrl] = account(creation = "2026-12-20T09:59:00.000Z", given = "Léa", family = "Martin")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, null, recentUnused = true), create(personal = ""))
        assertEquals(
            WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_OWNER),
            actions.attach(person(), "lea.martin@x.org", "", firstName = "Léa", lastName = "Martin") { it },
        )
        noReset()
    }

    @Test
    fun aTakenAddressGoogleCannotShowYetGetsNoSuggestion() = runBlocking {
        clock = nowMillis
        http.replies[DIRECTORY_USERS_URL] = taken
        http.default = NOT_FOUND_REPLY
        // 409 then 404: the account is there but Google's read lags. Another address would make a second account.
        http.replies[leaUrl] = NOT_FOUND_REPLY
        val wait = WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, null, retryLater = true)
        assertEquals(wait, create())
        // 409 then a read that fails: the same.
        http.replies[leaUrl] = HttpReply(0, "")
        assertEquals(wait, create())
        http.replies[leaUrl] = googleError(503, "The service is currently unavailable.", "backendError")
        assertEquals(wait, create())
        assertTrue(http.calls.none { it.url.startsWith("$DIRECTORY_USERS_URL/lea.martin2") })
        assertTrue(saved.isEmpty())
        // A numbered suggestion Google then refuses with no user behind it (a group): read a moment before, so
        // the next one is offered. A failed read still says to wait.
        val fromSuggestion = actions.create(person(), "Léa", "Martin", "lea.martin2@x.org", "lea@gmail.com", suggestFrom = "lea.martin@x.org", suggestAfter = 2) { it }
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, "lea.martin3@x.org"), fromSuggestion)
        http.replies["$DIRECTORY_USERS_URL/lea.martin2%40x.org"] = HttpReply(0, "")
        assertEquals(
            WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, null, retryLater = true),
            actions.create(person(), "Léa", "Martin", "lea.martin2@x.org", "lea@gmail.com", suggestFrom = "lea.martin@x.org", suggestAfter = 2) { it },
        )
    }

    @Test
    fun anAddressWhoseInsertGotNoAnswerIsNeverGivenANumberedSuggestion() = runBlocking {
        clock = nowMillis
        http.replies[DIRECTORY_USERS_URL] = HttpReply(0, "")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null), create())
        http.replies[DIRECTORY_USERS_URL] = taken
        http.default = NOT_FOUND_REPLY
        // Google now shows an account there that this app cannot tie to the card (another personal address).
        http.replies[leaUrl] = account(creation = "2026-12-20T09:59:00.000Z", recovery = "someone@gmail.com")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, null, recentUnused = true), create())
        // Even an old, used account: no lea.martin2@, the admin chooses.
        http.replies[leaUrl] = account(creation = "2025-02-01T10:00:00.000Z", login = "2025-03-01T10:00:00.000Z")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, null), create())
        assertTrue(http.calls.none { it.url.startsWith("$DIRECTORY_USERS_URL/lea.martin2") })
    }

    // endregion

    // region What Google must say before a password changes (I5, assumption 2)

    @Test
    fun aPasswordAlreadyChangedIsNeverResetNorTakenForALostAnswer() = runBlocking {
        http.replies[leaUrl] = account(mustChange = false, recovery = "lea@gmail.com")
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.PASSWORD_CHANGED), resend())
        clock = nowMillis
        http.replies[DIRECTORY_USERS_URL] = taken
        http.replies["$DIRECTORY_USERS_URL/lea.martin2%40x.org"] = NOT_FOUND_REPLY
        http.replies[leaUrl] = account(creation = "2026-12-20T09:59:00.000Z", mustChange = false, recovery = "lea@gmail.com")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, "lea.martin2@x.org"), create())
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.PASSWORD_CHANGED), actions.attach(person(), "lea.martin@x.org", "lea@gmail.com") { it })
        noReset()
    }

    @Test
    fun adminFlagsGoogleLeftOutAreNeitherAdminNorSafe() = runBlocking {
        for (reply in listOf(account(admin = null), account(delegated = null), account(admin = null, delegated = null))) {
            http.replies[leaUrl] = reply
            assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.ROLE_UNKNOWN), resend())
        }
        clock = nowMillis
        http.replies[DIRECTORY_USERS_URL] = taken
        http.replies["$DIRECTORY_USERS_URL/lea.martin2%40x.org"] = NOT_FOUND_REPLY
        http.replies[leaUrl] = account(creation = "2026-12-20T09:59:00.000Z", delegated = null, recovery = "lea@gmail.com")
        // Never taken for this app's own lost answer.
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, "lea.martin2@x.org"), create())
        noReset()
    }

    // endregion

    // region Resend (M4, M13, eventual consistency)

    @Test
    fun aResendForAnAddressAnotherCardShowsIsRefused() = runBlocking {
        otherCards += "lea.martin@x.org"
        http.replies[leaUrl] = account(recovery = "lea@gmail.com")
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_OWNER), resend())
        noReset()
    }

    @Test
    fun withoutAPersonalAddressAtGoogleTheNewPasswordIsShownNeverMailed() = runBlocking {
        // Created without one; a member has since typed an address on the card.
        http.replies[leaUrl] = account()
        assertEquals(WorkspaceCreateOutcome.Done(false, "Pw-1", withheld = true), resend(personal = "someone@gmail.com"))
        assertEquals(listOf("GET", "PUT"), http.calls.map { it.method })
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun aNewPasswordWithoutAnAnswerMayHaveChanged() = runBlocking {
        http.replies[leaUrl] = account(recovery = "lea@gmail.com")
        onSend = { method -> if (method == "PUT") http.replies[leaUrl] = HttpReply(0, "") }
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null, mayHaveApplied = true), resend())
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun anAccountGoogleDoesNotKnowYetIsNotGone() = runBlocking {
        clock = nowMillis
        http.replies[leaUrl] = NOT_FOUND_REPLY
        // Created a minute ago: Google is late, not the account gone.
        val aMinuteAgo = created.copy(at = nowMillis - 60_000L)
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.NOT_YET), resend(aMinuteAgo))
        clock += 60L * 60 * 1000
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.GONE), resend(aMinuteAgo))
        noReset()
    }

    // endregion

    // region The card the snapshot shows wins once it caught up (M2)

    @Test
    fun aCardMarkedActiveElsewhereIsNotReadAgain() = runBlocking {
        mailOk = false
        create()
        // This device wrote CREATED; another one saw the sign-in and wrote DONE, and the snapshot shows it now.
        val done = saved.last().copy(state = WorkspaceState.DONE)
        http.calls.clear()
        assertFalse(actions.refresh(person(done)))
        assertTrue(http.calls.isEmpty())
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), resend(done))
    }

    // endregion

    // region The simulation never acts on a real account; a block of a newer version is taken (C3, D3)

    @Test
    fun inTheSimulationARealAccountIsOnlyShown() = runBlocking {
        val realCard = created.copy(pendingGroups = listOf("bar@x.org"))
        http.replies[leaUrl] = account(recovery = "lea@gmail.com")
        val refused = WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.REAL_ACCOUNT)
        assertEquals(refused, simActions.resend(person(realCard), "lea@gmail.com") { it })
        assertEquals(refused, simActions.finish(person(realCard)))
        assertFalse(simActions.dismissPending(person(realCard)))
        assertFalse(simActions.refresh(person(realCard)))
        assertEquals(refused, simActions.attach(person(realCard), "lea.martin@x.org", "lea@gmail.com") { it })
        assertEquals(refused, simActions.create(person(realCard), "Léa", "Martin", "lea.martin@x.org", "lea@gmail.com") { it })
        assertTrue(http.calls.isEmpty())
        assertTrue(saved.isEmpty())
        // Its own simulated account: acted on as usual.
        assertEquals(WorkspaceCreateOutcome.Done(true, null), simActions.resend(person(created.copy(sim = true)), "lea@gmail.com") { it })
    }

    @Test
    fun aBlockFromANewerVersionIsNeverActedOn() = runBlocking {
        val newer = WorkspaceAccount(WorkspaceState.UNKNOWN, "lea.martin@x.org")
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), create(person(newer)))
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), actions.attach(person(newer), "lea.martin@x.org", "lea@gmail.com") { it })
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), resend(newer))
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), actions.finish(person(newer)))
        assertFalse(actions.refresh(person(newer)))
        // The snapshot is behind, the server already holds the newer block: nothing is created.
        serverCard = ServerCard.Found(active = true, workspace = newer)
        assertEquals(WorkspaceCreateOutcome.CardTaken("lea.martin@x.org"), create())
        assertTrue(http.calls.isEmpty())
        assertTrue(saved.isEmpty())
    }

    // endregion
}
