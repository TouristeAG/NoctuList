package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.workspace.DIRECTORY_URL
import com.eventmanager.app.onboarding.workspace.DIRECTORY_USERS_URL
import com.eventmanager.app.onboarding.workspace.DirectoryError
import com.eventmanager.app.onboarding.workspace.NotAllowedReason
import com.eventmanager.app.onboarding.workspace.NotResettableReason
import com.eventmanager.app.onboarding.workspace.PhotoOutcome
import com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions
import com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome
import com.eventmanager.app.onboarding.workspace.WorkspaceDirectory
import com.eventmanager.app.onboarding.workspace.WorkspaceExtras
import com.eventmanager.app.onboarding.workspace.WorkspaceFollowUp
import com.eventmanager.app.onboarding.workspace.WorkspacePhoto
import com.eventmanager.app.onboarding.workspace.WorkspaceStep
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The steps after the account: groups and photo, how they fail, what is kept on the card, and « Terminer ». */
class WorkspaceFollowUpTest {
    private val log = mutableListOf<String>()
    private val saved = mutableListOf<WorkspaceAccount>()
    private val http = FakeWorkspaceHttp()
    private var saveOk = true
    private var mailOk = true
    private var clock = 100L

    /** Runs before a card write answers: may hang or throw, as a write that never comes back. */
    private var onSave: (suspend (WorkspaceAccount) -> Unit)? = null

    /** Which card writes fail, by state, while the others work. */
    private val failingStates = mutableSetOf<WorkspaceState>()
    private var mailThrows = false
    private var domains = listOf("x.org")
    private var photo: WorkspacePhoto = WorkspacePhoto.None
    private val otherCards = mutableSetOf<String>()

    /** Calls whose answer never comes (a hung connection), by URL. */
    private val hanging = mutableSetOf<String>()
    private var onSend: (suspend (method: String, url: String) -> Unit)? = null
    private val steps = mutableListOf<WorkspaceStep>()

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)

    private val actions = WorkspaceAccountActions(
        directory = WorkspaceDirectory { method, url, body ->
            onSend?.invoke(method, url)
            if (url.substringBefore('?') in hanging) awaitCancellation()
            log += "http $method ${url.removePrefix(DIRECTORY_URL)}"
            http.send(method, url, body)
        },
        saveCard = { _, ws ->
            onSave?.invoke(ws)
            log += "card ${ws.state} ${ws.pendingGroups} ${ws.pendingPhoto}"
            saved += ws
            if (saveOk && ws.state !in failingStates) WorkspaceWrite.Saved(ws) else WorkspaceWrite.Failed
        },
        readCard = { ServerCard.Found(active = true, workspace = WorkspaceAccount()) },
        sendMail = { to, _ ->
            if (mailThrows) throw IllegalStateException("relay down")
            log += "mail $to"
            mailOk
        },
        newPassword = { "Pw-1" },
        now = { clock },
        verifiedDomains = { domains },
        otherCardHas = { _, address -> address.lowercase() in otherCards },
        mailTimeoutMs = 200L,
        photoOf = { photo },
        followUpTimeoutMs = 200L,
        followUpBudgetMs = 2_000L,
        retryDelayMs = 0L,
        cardTimeoutMs = 300L,
    )

    private fun person(ws: WorkspaceAccount = WorkspaceAccount(), status: OnboardingStatus = OnboardingStatus.ACTIVE) = OnboardingPerson(
        id = "p1", status = status, columnId = "c", order = 1.0, seen = true, createdAt = 1L,
        archivedAt = 0L, lastModified = 1L, source = OnboardingSource(OnboardingSourceKind.MANUAL), fields = emptyMap(),
        edited = emptySet(), checks = emptyMap(), note = "", workspace = ws,
    )

    private val groups = listOf("g1@x.org", "g2@x.org", "g3@x.org")
    private fun members(group: String) = "$DIRECTORY_URL/groups/${group.replace("@", "%40")}/members"
    private val photoUrl = "$DIRECTORY_USERS_URL/lea.martin%40x.org/photos/thumbnail"
    private val leaUrl = "$DIRECTORY_USERS_URL/lea.martin%40x.org"

    private suspend fun create(
        extras: WorkspaceExtras = WorkspaceExtras(groups = groups, orgUnitPath = "/Bénévoles", photo = true),
        personal: String = "lea@gmail.com",
    ) = actions.create(person(), "Léa", "Martin", "lea.martin@x.org", personal, extras = extras, onStep = { steps += it }) { "text $it" }

    @Test
    fun theAccountTheMailThenTheGroupsAndThePhoto() = runBlocking {
        photo = WorkspacePhoto.Image(jpeg)
        val outcome = create()
        assertEquals(WorkspaceCreateOutcome.Done(true, null, WorkspaceFollowUp(groupsAdded = groups, photo = PhotoOutcome.ADDED)), outcome)
        assertEquals(
            listOf(
                "http POST /users",
                "card CREATED [g1@x.org, g2@x.org, g3@x.org] true",
                "mail lea@gmail.com",
                "card MAIL_SENT [g1@x.org, g2@x.org, g3@x.org] true",
                "http POST /groups/g1%40x.org/members",
                "http POST /groups/g2%40x.org/members",
                "http POST /groups/g3%40x.org/members",
                "http PUT /users/lea.martin%40x.org/photos/thumbnail",
                "card MAIL_SENT [] false",
            ),
            log,
        )
        val insert = Json.parseToJsonElement(http.calls.first().body!!).jsonObject
        assertEquals("/Bénévoles", (insert["orgUnitPath"] as JsonPrimitive).content)
        assertEquals(
            listOf(WorkspaceStep.Account, WorkspaceStep.Mail, WorkspaceStep.Groups(0, 3), WorkspaceStep.Groups(1, 3), WorkspaceStep.Groups(2, 3), WorkspaceStep.Photo),
            steps,
        )
    }

    @Test
    fun nothingAskedNothingDone() = runBlocking {
        assertEquals(WorkspaceCreateOutcome.Done(true, null), create(WorkspaceExtras()))
        assertEquals(listOf("http POST /users", "card CREATED [] false", "mail lea@gmail.com", "card MAIL_SENT [] false"), log)
    }

    @Test
    fun failedGroupsKeepTheAccountThePasswordAndWhatIsLeft() = runBlocking {
        mailOk = false
        http.replies[members("g2@x.org")] = googleError(503, "The service is currently unavailable.", "backendError")
        http.replies[members("g3@x.org")] = googleError(403, "Rate Limit Exceeded", "rateLimitExceeded", errorDomain = "usageLimits")
        val outcome = create(WorkspaceExtras(groups = groups))
        assertEquals(
            WorkspaceCreateOutcome.Done(false, "Pw-1", WorkspaceFollowUp(groupsAdded = listOf("g1@x.org"), groupsLeft = listOf("g2@x.org", "g3@x.org"))),
            outcome,
        )
        // Each failed group was tried twice (a new account is not known everywhere at once).
        assertEquals(2, http.calls.count { it.url == members("g2@x.org") })
        assertEquals(WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", 100L, 0L, listOf("g2@x.org", "g3@x.org"), false), saved.last())
    }

    @Test
    fun aMemberAlreadyThereIsAddedAndAGoneGroupIsDropped() = runBlocking {
        http.replies[members("g1@x.org")] = googleError(409, "Member already exists.", "duplicate")
        http.replies[members("g2@x.org")] = googleError(404, "Resource Not Found: groupKey", "notFound")
        val outcome = create(WorkspaceExtras(groups = groups)) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(groupsAdded = listOf("g1@x.org", "g3@x.org"), groupsGone = listOf("g2@x.org")), outcome.followUp)
        assertEquals(1, http.calls.count { it.url == members("g2@x.org") })
        assertEquals(emptyList(), saved.last().pendingGroups)
    }

    @Test
    fun aNewAccountNotYetKnownToTheGroupIsTriedAgain() = runBlocking {
        var first = true
        onSend = { _, url ->
            if (url == members("g1@x.org") && first) {
                first = false
                http.replies[url] = googleError(404, "Resource Not Found: memberKey", "notFound")
            } else if (url == members("g1@x.org")) {
                http.replies.remove(url)
            }
        }
        val outcome = create(WorkspaceExtras(groups = listOf("g1@x.org"))) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(groupsAdded = listOf("g1@x.org")), outcome.followUp)
        assertEquals(2, http.calls.count { it.url == members("g1@x.org") })
    }

    @Test
    fun aMissingConsentStopsTheGroupsAndSaysSo() = runBlocking {
        http.default = HttpReply(200, "{}")
        val scope = googleError(403, "Request had insufficient authentication scopes.", "insufficientPermissions", detailReason = "ACCESS_TOKEN_SCOPE_INSUFFICIENT")
        groups.forEach { http.replies[members(it)] = scope }
        val outcome = create(WorkspaceExtras(groups = groups)) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(groupsLeft = groups, needsConsent = true), outcome.followUp)
        // One call is enough to know; the others are not even tried.
        assertEquals(1, http.calls.count { "/groups/" in it.url })
        assertEquals(groups, saved.last().pendingGroups)
    }

    @Test
    fun aHungGroupCallTimesOutAndStaysToDo() = runBlocking {
        hanging += members("g2@x.org")
        val outcome = create(WorkspaceExtras(groups = groups)) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(groupsAdded = listOf("g1@x.org", "g3@x.org"), groupsLeft = listOf("g2@x.org")), outcome.followUp)
        assertEquals(listOf("g2@x.org"), saved.last().pendingGroups)
        assertTrue(outcome.mailSent)
    }

    @Test
    fun thePhotoFailsAloneAndStaysToDo() = runBlocking {
        photo = WorkspacePhoto.Image(jpeg)
        http.replies[photoUrl] = googleError(503, "Backend Error", "backendError")
        val outcome = create(WorkspaceExtras(photo = true)) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(photo = PhotoOutcome.LEFT), outcome.followUp)
        assertTrue(saved.last().pendingPhoto)
        // A photo that cannot be read now is also left to do; a card without a photo any more is not.
        saved.clear()
        http.replies[leaUrl] = account()
        photo = WorkspacePhoto.Unreadable
        val again = actions.finish(person(saved0()), onStep = {}) as WorkspaceCreateOutcome.Finished
        assertEquals(PhotoOutcome.LEFT, again.followUp.photo)
    }

    private fun saved0() = WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 100L, 100L, pendingPhoto = true)

    @Test
    fun aPhotoGoogleCannotTakeIsDropped() = runBlocking {
        photo = WorkspacePhoto.Image(byteArrayOf(1, 2, 3))
        val outcome = create(WorkspaceExtras(photo = true)) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(photo = PhotoOutcome.DROPPED), outcome.followUp)
        assertFalse(saved.last().pendingPhoto)
        photo = WorkspacePhoto.None
        http.calls.clear()
        http.replies[leaUrl] = account()
        val none = actions.finish(person(saved0()), onStep = {}) as WorkspaceCreateOutcome.Finished
        assertEquals(PhotoOutcome.NONE, none.followUp.photo)
        assertFalse(saved.last().pendingPhoto)
    }

    @Test
    fun aRefusedPhoneIsLeftOutRatherThanTheAccount() = runBlocking {
        var inserts = 0
        onSend = { method, url ->
            if (method == "POST" && url == DIRECTORY_USERS_URL) {
                inserts++
                if (inserts == 1) http.replies[url] = googleError(400, "Invalid Input: recovery_phone", "invalid") else http.replies.remove(url)
            }
        }
        val extras = WorkspaceExtras(phone = "079 123 45 67", recoveryPhone = "+41791234567")
        val outcome = create(extras) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(detailsDropped = true), outcome.followUp)
        val second = Json.parseToJsonElement(http.calls[1].body!!).jsonObject
        assertFalse("recoveryPhone" in second || "phones" in second)
    }

    @Test
    fun aRefusedAddressIsRefusedEvenWithoutThePhone() = runBlocking {
        // The address itself refused: the same error, and one try without the details only.
        val extras = WorkspaceExtras(phone = "079 123 45 67", recoveryPhone = "+41791234567")
        http.replies[DIRECTORY_USERS_URL] = googleError(400, "Invalid Input: primary_user_email", "invalid")
        val refused = actions.create(person(), "Léa", "Martin", "lea.other@x.org", "lea@gmail.com", extras = extras) { it }
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.INVALID, 400, null), refused)
        assertEquals(2, http.calls.size)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aMissingUnitRefusesTheCreation() = runBlocking {
        http.replies[DIRECTORY_USERS_URL] = googleError(400, "Invalid Input: INVALID_OU_ID", "invalid")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.ORG_UNIT, 400, null), create())
        assertEquals(1, http.calls.size)
        assertTrue(saved.isEmpty() && log.none { it.startsWith("mail") })
    }

    @Test
    fun aCardThatCouldNotBeWrittenStillGetsItsGroupsButKeepsNothing() = runBlocking {
        saveOk = false
        http.replies[members("g3@x.org")] = googleError(503, "Backend Error", "backendError")
        val outcome = create(WorkspaceExtras(groups = groups))
        assertEquals(
            WorkspaceCreateOutcome.CreatedNotSaved(
                "Pw-1",
                WorkspaceFollowUp(groupsAdded = listOf("g1@x.org", "g2@x.org"), groupsLeft = listOf("g3@x.org"), leftSaved = false),
            ),
            outcome,
        )
        assertEquals(1, saved.size)
        assertFalse("Pw-1" in outcome.toString())
    }

    @Test
    fun theFollowUpsRunToTheirEndWhenTheCallerIsCancelled() = runBlocking {
        var caller: Job? = null
        onSend = { _, url ->
            if (url == members("g1@x.org")) {
                caller?.cancel()
                yield()
            }
        }
        val job = launch { create(WorkspaceExtras(groups = groups)) }
        caller = job
        job.join()
        assertEquals(3, http.calls.count { "/groups/" in it.url })
        assertEquals(emptyList(), saved.last().pendingGroups)
        assertTrue(log.contains("mail lea@gmail.com"))
    }

    private val pending = WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 5L, 6L, listOf("g2@x.org", "g3@x.org"), true)

    /** An account as `users.get` returns it. */
    private fun account(primary: String = "lea.martin@x.org", login: String = "1970-01-01T00:00:00.000Z", admin: Boolean = false) = HttpReply(
        200,
        """{"primaryEmail":"$primary","lastLoginTime":"$login","isAdmin":$admin,"isDelegatedAdmin":false,"changePasswordAtNextLogin":true,""" +
            """"creationTime":"2026-12-20T09:00:00.000Z"}""",
    )

    @Test
    fun finishingDoesWhatIsLeftAndClearsIt() = runBlocking {
        http.replies[leaUrl] = account()
        photo = WorkspacePhoto.Image(jpeg)
        val outcome = actions.finish(person(pending), onStep = { steps += it })
        assertEquals(WorkspaceCreateOutcome.Finished(WorkspaceFollowUp(groupsAdded = listOf("g2@x.org", "g3@x.org"), photo = PhotoOutcome.ADDED)), outcome)
        assertEquals(
            listOf(
                "http GET /users/lea.martin%40x.org?fields=primaryEmail,lastLoginTime,changePasswordAtNextLogin,isAdmin,isDelegatedAdmin,creationTime,recoveryEmail,name",
                "http POST /groups/g2%40x.org/members",
                "http POST /groups/g3%40x.org/members",
                "http PUT /users/lea.martin%40x.org/photos/thumbnail",
                "card MAIL_SENT [] false",
            ),
            log,
        )
        // Never a new password, nothing deleted.
        assertTrue(http.calls.none { it.method == "PUT" && it.url == leaUrl })
        assertTrue(http.calls.none { it.method == "DELETE" })
    }

    @Test
    fun tryingAgainRightAfterACreationUsesWhatThisDeviceWrote() = runBlocking {
        // « Réessayer » in the same window: the card on screen does not show the new account yet.
        http.replies[members("g2@x.org")] = googleError(503, "The service is currently unavailable.", "backendError")
        create(WorkspaceExtras(groups = groups))
        http.replies.remove(members("g2@x.org"))
        http.replies[leaUrl] = account()
        val outcome = actions.finish(person(), onStep = {})
        assertEquals(WorkspaceCreateOutcome.Finished(WorkspaceFollowUp(groupsAdded = listOf("g2@x.org"))), outcome)
        assertEquals(emptyList(), saved.last().pendingGroups)
        assertEquals("lea.martin@x.org", saved.last().email)
    }

    @Test
    fun finishingNeverTakesBackAnAccountMarkedActiveElsewhere() = runBlocking {
        http.replies[members("g2@x.org")] = googleError(503, "The service is currently unavailable.", "backendError")
        create(WorkspaceExtras(groups = groups))
        http.replies.remove(members("g2@x.org"))
        http.replies[leaUrl] = account(login = "2026-12-01T10:00:00.000Z")
        // Another device saw the first sign-in and marked the card DONE; this one last wrote MAIL_SENT.
        val shown = saved.last().copy(state = WorkspaceState.DONE)
        actions.finish(person(shown), onStep = {})
        assertEquals(WorkspaceState.DONE, saved.last().state)
        assertEquals(emptyList(), saved.last().pendingGroups)
    }

    @Test
    fun finishingTwiceIsHarmless() = runBlocking {
        http.replies[leaUrl] = account()
        http.replies[members("g2@x.org")] = googleError(409, "Member already exists.", "duplicate")
        val first = actions.finish(person(pending.copy(pendingPhoto = false)), onStep = {}) as WorkspaceCreateOutcome.Finished
        assertEquals(listOf("g2@x.org", "g3@x.org"), first.followUp.groupsAdded)
        // The same stale card a second time: the groups already have the person, nothing breaks.
        http.replies[members("g3@x.org")] = googleError(409, "Member already exists.", "duplicate")
        val second = actions.finish(person(pending.copy(pendingPhoto = false)), onStep = {}) as WorkspaceCreateOutcome.Finished
        assertEquals(listOf("g2@x.org", "g3@x.org"), second.followUp.groupsAdded)
        assertEquals(emptyList(), saved.last().pendingGroups)
    }

    @Test
    fun aPhotoIsNotPutOnAnAccountThatWasUsed() = runBlocking {
        http.replies[leaUrl] = account(login = "2026-12-20T12:00:00.000Z")
        photo = WorkspacePhoto.Image(jpeg)
        val outcome = actions.finish(person(pending.copy(pendingGroups = emptyList())), onStep = {}) as WorkspaceCreateOutcome.Finished
        assertEquals(PhotoOutcome.SIGNED_IN, outcome.followUp.photo)
        assertTrue(http.calls.none { it.url == photoUrl })
        assertFalse(saved.last().pendingPhoto)
    }

    @Test
    fun finishingIsRefusedForAnAccountThisCardDoesNotOwn() = runBlocking {
        // Long after the creation: a 404 means the account is gone, not that Google is late.
        clock = 5L + 60 * 60 * 1000
        val cases = listOf(
            account(admin = true) to WorkspaceCreateOutcome.NotResettable(NotResettableReason.ADMIN),
            account(primary = "boss@x.org") to WorkspaceCreateOutcome.NotResettable(NotResettableReason.GONE),
            NOT_FOUND_REPLY to WorkspaceCreateOutcome.NotResettable(NotResettableReason.GONE),
            HttpReply(0, "") to WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null),
        )
        for ((reply, expected) in cases) {
            http.replies[leaUrl] = reply
            assertEquals(expected, actions.finish(person(pending), onStep = {}), reply.body)
        }
        http.replies[leaUrl] = account()
        otherCards += "lea.martin@x.org"
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_OWNER), actions.finish(person(pending), onStep = {}))
        otherCards.clear()
        assertEquals(
            WorkspaceCreateOutcome.NotResettable(NotResettableReason.DOMAIN),
            actions.finish(person(pending.copy(email = "lea@other.org")), onStep = {}),
        )
        domains = emptyList()
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.NO_DOMAINS), actions.finish(person(pending), onStep = {}))
        domains = listOf("x.org")
        // Nothing left, no account, or a card that is not active: nothing is sent.
        http.calls.clear()
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), actions.finish(person(pending.copy(pendingGroups = emptyList(), pendingPhoto = false)), onStep = {}))
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), actions.finish(person(WorkspaceAccount()), onStep = {}))
        assertEquals(WorkspaceCreateOutcome.NotAllowed(NotAllowedReason.CARD), actions.finish(person(pending, OnboardingStatus.ARCHIVED), onStep = {}))
        assertTrue(http.calls.isEmpty())
        assertTrue(http.calls.none { "/groups/" in it.url })
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aRefreshAfterAFinishKeepsWhatTheFinishWrote() = runBlocking {
        http.replies[leaUrl] = account()
        actions.finish(person(pending.copy(pendingPhoto = false)), onStep = {})
        // The person signs in; the card object on screen is still the one from before the finish.
        http.replies[leaUrl] = HttpReply(200, """{"lastLoginTime":"2026-12-21T10:00:00.000Z","changePasswordAtNextLogin":false}""")
        assertTrue(actions.refresh(person(pending.copy(pendingPhoto = false))))
        assertEquals(WorkspaceAccount(WorkspaceState.DONE, "lea.martin@x.org", 5L, 6L), saved.last())
    }

    // region A card write or a step after the insert that hangs or throws (I3, I4, M3)

    @Test
    fun aCardWriteThatNeverAnswersStillGivesThePassword() = runBlocking {
        onSave = { awaitCancellation() }
        val started = System.currentTimeMillis()
        val outcome = create(WorkspaceExtras())
        assertEquals(WorkspaceCreateOutcome.CreatedNotSaved("Pw-1"), outcome)
        assertTrue(System.currentTimeMillis() - started < 5_000L)
        assertTrue(log.none { it.startsWith("mail") })
    }

    @Test
    fun aCardWriteThatThrowsStillGivesThePassword() = runBlocking {
        onSave = { throw IllegalStateException("PERMISSION_DENIED") }
        assertEquals(WorkspaceCreateOutcome.CreatedNotSaved("Pw-1"), create(WorkspaceExtras()))
    }

    @Test
    fun aCardWriteCancelledFromInsideStillGivesThePassword() = runBlocking {
        onSave = { throw kotlinx.coroutines.CancellationException("the store was closed") }
        assertEquals(WorkspaceCreateOutcome.CreatedNotSaved("Pw-1"), create(WorkspaceExtras()))
    }

    @Test
    fun aMailThatThrowsShowsThePassword() = runBlocking {
        mailThrows = true
        assertEquals(WorkspaceCreateOutcome.Done(false, "Pw-1"), create(WorkspaceExtras()))
    }

    @Test
    fun aPhotoReadThatThrowsLeavesThePhotoAndTheRunEnds() = runBlocking {
        val throwing = WorkspaceAccountActions(
            directory = WorkspaceDirectory(http),
            saveCard = { _, ws -> saved += ws; WorkspaceWrite.Saved(ws) },
            readCard = { ServerCard.Found(active = true, workspace = WorkspaceAccount()) },
            sendMail = { _, _ -> true },
            newPassword = { "Pw-1" },
            now = { clock },
            verifiedDomains = { domains },
            otherCardHas = { _, _ -> false },
            photoOf = { throw IllegalStateException("storage down") },
            followUpTimeoutMs = 200L,
            retryDelayMs = 0L,
        )
        val outcome = throwing.create(person(), "Léa", "Martin", "lea.martin@x.org", "lea@gmail.com", extras = WorkspaceExtras(photo = true)) { it }
        assertEquals(WorkspaceCreateOutcome.Done(true, null, WorkspaceFollowUp(photo = PhotoOutcome.LEFT)), outcome)
        assertTrue(saved.last().pendingPhoto)
    }

    @Test
    fun aMarkThatFailedIsWrittenByTheNextWriteEvenWithNothingLeft() = runBlocking {
        failingStates += WorkspaceState.MAIL_SENT
        create(WorkspaceExtras())
        assertEquals(listOf(WorkspaceState.CREATED, WorkspaceState.MAIL_SENT, WorkspaceState.MAIL_SENT), saved.map { it.state })
        failingStates.clear()
        // The card did not say MAIL_SENT after the first try: a second write carries it.
        assertEquals(WorkspaceState.MAIL_SENT, saved.last().state)
    }

    @Test
    fun aBlockingCallCannotHoldTheRunPastItsTime() = runBlocking {
        // A call stuck in blocking I/O that ignores cancellation, as the Google transport does.
        val blocking = WorkspaceAccountActions(
            directory = WorkspaceDirectory { method, url, body ->
                if ("/groups/" in url) Thread.sleep(3_000L)
                http.send(method, url, body)
            },
            saveCard = { _, ws -> saved += ws; WorkspaceWrite.Saved(ws) },
            readCard = { ServerCard.Found(active = true, workspace = WorkspaceAccount()) },
            sendMail = { _, _ -> true },
            newPassword = { "Pw-1" },
            now = { clock },
            verifiedDomains = { domains },
            otherCardHas = { _, _ -> false },
            followUpTimeoutMs = 200L,
            followUpBudgetMs = 600L,
            retryDelayMs = 0L,
        )
        val started = System.currentTimeMillis()
        val outcome = blocking.create(person(), "Léa", "Martin", "lea.martin@x.org", "lea@gmail.com", extras = WorkspaceExtras(groups = groups)) { it }
        val took = System.currentTimeMillis() - started
        assertTrue(took < 2_000L, "took $took ms")
        assertEquals(groups, (outcome as WorkspaceCreateOutcome.Done).followUp.groupsLeft)
        assertEquals(groups, saved.last().pendingGroups)
    }

    // endregion

    // region One group that always fails (I8)

    @Test
    fun aGroupThatAlwaysRefusesDoesNotBlockTheOthers() = runBlocking {
        http.replies[members("g1@x.org")] = googleError(403, "Not Authorized to access this resource/api", "forbidden")
        val outcome = create(WorkspaceExtras(groups = groups)) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(groupsAdded = listOf("g2@x.org", "g3@x.org"), groupsLeft = listOf("g1@x.org")), outcome.followUp)
        // A 403 is not tried a second time.
        assertEquals(1, http.calls.count { it.url == members("g1@x.org") })
        assertEquals(listOf("g1@x.org"), saved.last().pendingGroups)
        // « Terminer » meets it again and still adds nothing else wrongly; « Ignorer le reste » clears it for good.
        http.replies[leaUrl] = account()
        val again = actions.finish(person(saved.last()), onStep = {}) as WorkspaceCreateOutcome.Finished
        assertEquals(listOf("g1@x.org"), again.followUp.groupsLeft)
        assertTrue(actions.dismissPending(person(saved.last())))
        assertEquals(WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 100L, 100L), saved.last())
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), actions.finish(person(saved.last()), onStep = {}))
    }

    @Test
    fun ignoringTheRestNeedsAnAccountAndKeepsIt() = runBlocking {
        assertFalse(actions.dismissPending(person(WorkspaceAccount())))
        assertFalse(actions.dismissPending(person(pending, OnboardingStatus.ARCHIVED)))
        assertTrue(saved.isEmpty())
        assertTrue(actions.dismissPending(person(pending)))
        assertEquals(pending.copy(pendingGroups = emptyList(), pendingPhoto = false), saved.single())
        assertTrue(http.calls.isEmpty())
    }

    // endregion

    // region A new account Google does not know everywhere yet (M6, assumption 5)

    @Test
    fun aPhotoRefusedRightAfterTheCreationIsLeftNotDropped() = runBlocking {
        photo = WorkspacePhoto.Image(jpeg)
        http.replies[photoUrl] = googleError(400, "Invalid Input: photoData", "invalid")
        val outcome = create(WorkspaceExtras(photo = true)) as WorkspaceCreateOutcome.Done
        assertEquals(PhotoOutcome.LEFT, outcome.followUp.photo)
        assertEquals(2, http.calls.count { it.url == photoUrl })
        assertTrue(saved.last().pendingPhoto)
        // Long after, the same refusal means Google cannot take it.
        clock += 60L * 60 * 1000
        http.replies[leaUrl] = account()
        val later = actions.finish(person(saved.last()), onStep = {}) as WorkspaceCreateOutcome.Finished
        assertEquals(PhotoOutcome.DROPPED, later.followUp.photo)
        assertFalse(saved.last().pendingPhoto)
    }

    @Test
    fun aFinishRightAfterTheCreationIsNotToldTheAccountIsGone() = runBlocking {
        http.replies[members("g2@x.org")] = googleError(503, "Backend Error", "backendError")
        create(WorkspaceExtras(groups = groups))
        http.replies[leaUrl] = NOT_FOUND_REPLY
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.NOT_YET), actions.finish(person(saved.last()), onStep = {}))
        assertEquals(listOf("g2@x.org"), saved.last().pendingGroups)
    }

    // endregion
}
