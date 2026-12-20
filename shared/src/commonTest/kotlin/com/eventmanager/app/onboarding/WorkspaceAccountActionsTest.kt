package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.workspace.DIRECTORY_USERS_URL
import com.eventmanager.app.onboarding.workspace.DirectoryError
import com.eventmanager.app.onboarding.workspace.NotResettableReason
import com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions
import com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome
import com.eventmanager.app.onboarding.workspace.WorkspaceDirectory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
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

    private val actions = WorkspaceAccountActions(
        directory = WorkspaceDirectory { method, url, body ->
            log += "http $method"
            gate?.await()
            http.send(method, url, body)
        },
        saveCard = { _, ws -> log += "card ${ws.state}"; saved += ws; saveOk },
        sendMail = { to, text -> log += "mail $to $text"; mailOk },
        newPassword = { "Pw-1" },
        now = { clock++ },
        verifiedDomains = { domains },
    )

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

    @Test
    fun aTakenAddressSuggestsTheNextAndWritesNothing() = runBlocking {
        http.replies[DIRECTORY_USERS_URL] = HttpReply(409, "Entity already exists.")
        http.replies["$DIRECTORY_USERS_URL/lea.martin2%40x.org"] = HttpReply(404, "Resource Not Found: userKey")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.TAKEN, 409, "lea.martin2@x.org"), create())
        assertTrue(saved.isEmpty())
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun anyRefusalWritesAndSendsNothing() = runBlocking {
        http.default = HttpReply(403, "Not Authorized to access this resource/api")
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
        assertEquals(WorkspaceCreateOutcome.NotAllowed, second.await())
        open.complete(Unit)
        assertEquals(WorkspaceCreateOutcome.Done(true, null), first.await())
        // A later press with the same stale card does not create again either.
        assertEquals(WorkspaceCreateOutcome.NotAllowed, create())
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
    ): HttpReply {
        val parts = mutableListOf("\"kind\":\"admin#directory#user\"", "\"primaryEmail\":\"$primary\"", "\"creationTime\":\"$creation\"")
        if (login != null) parts += "\"lastLoginTime\":\"$login\""
        if (admin != null) parts += "\"isAdmin\":$admin"
        if (delegated != null) parts += "\"isDelegatedAdmin\":$delegated"
        parts += "\"changePasswordAtNextLogin\":true"
        return HttpReply(200, parts.joinToString(",", "{", "}"))
    }

    private suspend fun resend(ws: WorkspaceAccount = created, status: OnboardingStatus = OnboardingStatus.ACTIVE) =
        actions.resend(person(ws, status), "lea@gmail.com") { "again $it" }

    private fun noReset() {
        assertTrue(http.calls.none { it.method == "PUT" }, "a password reset was sent")
        assertTrue(saved.isEmpty())
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun resendOnlyInCreatedOrMailSent() = runBlocking {
        http.replies[leaUrl] = account()
        assertEquals(WorkspaceCreateOutcome.NotAllowed, resend(created.copy(state = WorkspaceState.DONE)))
        assertEquals(WorkspaceCreateOutcome.NotAllowed, resend(WorkspaceAccount()))
        assertTrue(http.calls.isEmpty())
        assertEquals(WorkspaceCreateOutcome.Done(true, null), resend())
        assertEquals(listOf("GET", "PUT"), http.calls.map { it.method })
        assertTrue(http.calls[0].url.startsWith("$leaUrl?fields="))
        assertEquals(leaUrl, http.calls[1].url)
        assertEquals(listOf("http GET", "http PUT", "mail lea@gmail.com again Pw-1", "card MAIL_SENT"), log)
        assertEquals(WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 5L, 100L), saved.single())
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
        for (reply in listOf(account(admin = true), account(delegated = true), account(admin = null), account(delegated = null))) {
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
        http.replies[leaUrl] = HttpReply(404, "Resource Not Found: userKey")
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
            assertEquals(WorkspaceCreateOutcome.NotAllowed, resend(status = status))
            assertFalse(actions.refresh(person(created, status)))
            assertEquals(WorkspaceCreateOutcome.NotAllowed, actions.create(person(status = status), "Léa", "Martin", "lea.martin@x.org", "lea@gmail.com") { it })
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
}
