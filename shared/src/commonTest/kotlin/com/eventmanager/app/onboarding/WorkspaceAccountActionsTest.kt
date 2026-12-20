package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.workspace.DIRECTORY_USERS_URL
import com.eventmanager.app.onboarding.workspace.DirectoryError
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
    )

    private fun person(ws: WorkspaceAccount = WorkspaceAccount()) = OnboardingPerson(
        id = "p1", status = OnboardingStatus.ACTIVE, columnId = "c", order = 1.0, seen = true, createdAt = 1L,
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

    @Test
    fun resendOnlyInCreatedOrMailSent() = runBlocking {
        val ws = WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", 5L, 0L)
        assertEquals(WorkspaceCreateOutcome.NotAllowed, actions.resend(person(ws.copy(state = WorkspaceState.DONE)), "lea@gmail.com") { it })
        assertEquals(WorkspaceCreateOutcome.NotAllowed, actions.resend(person(), "lea@gmail.com") { it })
        assertTrue(http.calls.isEmpty())
        assertEquals(WorkspaceCreateOutcome.Done(true, null), actions.resend(person(ws), "lea@gmail.com") { "again $it" })
        assertEquals("PUT", http.calls.single().method)
        assertEquals(listOf("http PUT", "mail lea@gmail.com again Pw-1", "card MAIL_SENT"), log)
        assertEquals(WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 5L, 100L), saved.single())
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
