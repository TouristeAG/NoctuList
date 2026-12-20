package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.workspace.DIRECTORY_USERS_URL
import com.eventmanager.app.onboarding.workspace.DirectoryError
import com.eventmanager.app.onboarding.workspace.DirectoryResult
import com.eventmanager.app.onboarding.workspace.FileSimulationStore
import com.eventmanager.app.onboarding.workspace.MemberResult
import com.eventmanager.app.onboarding.workspace.NotResettableReason
import com.eventmanager.app.onboarding.workspace.PhotoOutcome
import com.eventmanager.app.onboarding.workspace.SimulatedMail
import com.eventmanager.app.onboarding.workspace.SimulationStore
import com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions
import com.eventmanager.app.onboarding.workspace.WorkspaceConsent
import com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome
import com.eventmanager.app.onboarding.workspace.WorkspaceDirectory
import com.eventmanager.app.onboarding.workspace.WorkspaceExtras
import com.eventmanager.app.onboarding.workspace.WorkspaceFollowUp
import com.eventmanager.app.onboarding.workspace.WorkspaceGroup
import com.eventmanager.app.onboarding.workspace.WorkspaceHttp
import com.eventmanager.app.onboarding.workspace.WorkspaceOrgUnit
import com.eventmanager.app.onboarding.workspace.WorkspacePhoto
import com.eventmanager.app.onboarding.workspace.WorkspaceSimulation
import com.eventmanager.app.onboarding.workspace.parseSimulationScenario
import com.eventmanager.app.onboarding.workspace.workspaceConsent
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The real [WorkspaceAccountActions] and [WorkspaceDirectory] against the simulated Workspace: every path the owner
 * can try by hand in the test session, and each switch of the scenario.
 */
class WorkspaceSimulationTest {
    private class MemoryStore(var scenario: String?) : SimulationStore {
        var state: String? = null
        override fun readScenario(): String? = scenario
        override fun readState(): String? = state
        override fun writeState(text: String) {
            state = text
        }
        override fun clearState() {
            state = null
        }
    }

    private var clock = 1_800_000_000_000L
    private val paused = mutableListOf<Long>()
    private val logLines = mutableListOf<String>()
    private val store = MemoryStore(scenario())
    private val simulation = WorkspaceSimulation(store, now = { clock }, pause = { paused += it }, log = { logLines += it })
    private val mails = mutableListOf<String>()
    private val cards = mutableMapOf<String, WorkspaceAccount>()
    private val otherCards = mutableSetOf<String>()
    private var photo: WorkspacePhoto = WorkspacePhoto.None
    private var http: WorkspaceHttp = simulation.http
    private val passwords = generateSequence(1) { it + 1 }.map { "Temp-Pass-$it-xyz" }.iterator()

    private val directory = WorkspaceDirectory { method, url, body -> http.send(method, url, body) }
    private val actions = WorkspaceAccountActions(
        directory = directory,
        // The card store as the server's compare-and-set keeps it.
        saveCard = { id, ws ->
            val stored = cards[id] ?: WorkspaceAccount()
            when {
                workspaceWriteAllowed(stored, ws) -> WorkspaceWrite.Saved(ws).also { cards[id] = ws }
                sameWorkspaceRecord(stored, ws) -> ws.copy(state = stored.state).let { WorkspaceWrite.Saved(it).also { _ -> cards[id] = it } }
                else -> WorkspaceWrite.Conflict(stored)
            }
        },
        readCard = { id -> ServerCard.Found(active = true, workspace = cards[id] ?: WorkspaceAccount()) },
        sendMail = { to, _ -> mails += to; true },
        newPassword = { passwords.next() },
        now = { clock },
        verifiedDomains = { listOf("asso-test.example") },
        otherCardHas = { _, address -> address.lowercase() in otherCards },
        mailTimeoutMs = 1_000L,
        photoOf = { photo },
        followUpTimeoutMs = 1_000L,
        followUpBudgetMs = 5_000L,
        retryDelayMs = 0L,
    )

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)

    private fun scenario(switches: String = "", extra: String = ""): String = """
        // Commentaire : ignoré.
        {
          "domains": ["asso-test.example"],
          "orgUnits": [{"path": "/Bénévoles", "name": "Bénévoles"}, {"path": "/Staff", "name": "Staff"}, {"path": "/Bénévoles/Bar"}],
          "groups": [
            {"email": "benevoles@asso-test.example", "name": "Bénévoles"},
            {"email": "accueil@asso-test.example", "name": "Accueil", "members": ["marc.dupont@asso-test.example"]},
            {"email": "lea.martin2@asso-test.example", "name": "Un groupe au nom piège"}
          ],
          "users": [
            {"email": "marc.dupont@asso-test.example", "firstName": "Marc", "lastName": "Dupont", "signedIn": true, "createdHoursAgo": 5000},
            {"email": "admin@asso-test.example", "firstName": "Ada", "lastName": "Admin", "admin": true, "signedIn": true},
            {"email": "nina.roux@asso-test.example", "firstName": "Nina", "lastName": "Roux", "recoveryEmail": "nina@gmail.com", "createdHoursAgo": 2},
            {"email": "lea.martin@asso-test.example", "firstName": "Léa", "lastName": "Martin", "signedIn": true, "aliases": ["lea@asso-test.example"]}
          ]
          $extra,
          "switches": { $switches }
        }
    """.trimIndent()

    private fun switch(switches: String, extra: String = "") {
        store.scenario = scenario(switches, extra)
    }

    private fun person(id: String = "p1", ws: WorkspaceAccount = cards[id] ?: WorkspaceAccount()) = OnboardingPerson(
        id = id, status = OnboardingStatus.ACTIVE, columnId = "c", order = 1.0, seen = true, createdAt = 1L,
        archivedAt = 0L, lastModified = 1L, source = OnboardingSource(OnboardingSourceKind.MANUAL), fields = emptyMap(),
        edited = emptySet(), checks = emptyMap(), note = "", workspace = ws,
    )

    private suspend fun create(
        address: String = "zoe.blanc@asso-test.example",
        extras: WorkspaceExtras = WorkspaceExtras(),
        id: String = "p1",
        personal: String = "zoe@gmail.com",
        suggestFrom: String? = null,
        suggestAfter: Int = 1,
    ) = actions.create(person(id), "Zoé", "Blanc", address, personal, suggestFrom, suggestAfter, extras = extras) { "Bienvenue $it" }

    private suspend fun info(address: String) = (directory.get(address) as DirectoryResult.Ok).value

    // region The way it should go

    @Test
    fun aCreationWithGroupsUnitPhotoAndCardDetails() = runBlocking {
        photo = WorkspacePhoto.Image(jpeg)
        val extras = WorkspaceExtras(
            groups = listOf("benevoles@asso-test.example", "accueil@asso-test.example"),
            orgUnitPath = "/Bénévoles",
            phone = "+41 79 123 45 67",
            recoveryPhone = "+41791234567",
            photo = true,
        )
        val outcome = create(extras = extras)
        assertEquals(
            WorkspaceCreateOutcome.Done(true, null, WorkspaceFollowUp(groupsAdded = extras.groups, photo = PhotoOutcome.ADDED)),
            outcome,
        )
        assertEquals(listOf("zoe@gmail.com"), mails)
        assertEquals(WorkspaceState.MAIL_SENT, cards["p1"]?.state)
        assertEquals(emptyList(), cards["p1"]?.pendingGroups)
        val zoe = info("zoe.blanc@asso-test.example")
        assertEquals(0L, zoe.lastLoginMillis)
        assertTrue(zoe.mustChangePassword)
        assertEquals("zoe@gmail.com", zoe.recoveryEmail)
        assertEquals(clock, zoe.creationMillis)
        assertFalse(zoe.isAdmin || zoe.isDelegatedAdmin)
        val state = store.state!!
        assertTrue("\"orgUnitPath\": \"/Bénévoles\"" in state, state)
        assertTrue("\"photo\": true" in state)
        assertTrue("\"recoveryPhone\": \"+41791234567\"" in state)
        // Never a password in the state, only that one was set.
        assertFalse("Temp-Pass" in state)
        assertTrue("\"passwordSet\": true" in state)
        // Both groups hold the new account.
        assertEquals(MemberResult.Added, directory.addMember("benevoles@asso-test.example", "zoe.blanc@asso-test.example"))
        assertTrue(logLines.contains("members.insert 409"))
        // The log has the call and the status, never an address.
        assertTrue(logLines.none { '@' in it }, logLines.toString())
    }

    @Test
    fun theStateSurvivesARestart() = runBlocking {
        val dir = Files.createTempDirectory("fake-ws").toFile()
        try {
            val file = File(dir, "fake-workspace.json").apply { writeText(scenario()) }
            val first = WorkspaceSimulation(FileSimulationStore(file))
            val user = """{"primaryEmail":"zoe.blanc@asso-test.example","name":{"givenName":"Zoé","familyName":"Blanc"},"password":"Secret-123-abc","changePasswordAtNextLogin":true,"recoveryEmail":"zoe@gmail.com"}"""
            assertEquals(200, first.http.send("POST", DIRECTORY_USERS_URL, user).status)
            val stateFile = File(dir, "fake-workspace-state.json")
            assertTrue(stateFile.isFile)
            assertFalse("Secret-123-abc" in stateFile.readText())
            val second = WorkspaceDirectory(WorkspaceSimulation(FileSimulationStore(file)).http)
            val got = (second.get("zoe.blanc@asso-test.example") as DirectoryResult.Ok).value
            assertEquals("zoe@gmail.com", got.recoveryEmail)
            assertEquals(0L, got.lastLoginMillis)
            // Deleting the state starts over.
            stateFile.delete()
            assertEquals(DirectoryResult.Failed(DirectoryError.NOT_FOUND, 404), second.get("zoe.blanc@asso-test.example"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun theFirstSignInFinishesTheCard() = runBlocking {
        create()
        assertFalse(actions.refresh(person()))
        assertTrue(simulation.neverSignedIn("zoe.blanc@asso-test.example"))
        clock += 60_000L
        assertTrue(simulation.markSignedIn("zoe.blanc@asso-test.example"))
        assertFalse(simulation.neverSignedIn("zoe.blanc@asso-test.example"))
        assertTrue(actions.refresh(person()))
        assertEquals(WorkspaceState.DONE, cards["p1"]?.state)
        assertFalse(simulation.markSignedIn("personne@asso-test.example"))
    }

    // endregion

    // region Taken addresses, lost answers, resend

    @Test
    fun aTakenAddressGetsASuggestionThatSkipsAGroup() = runBlocking {
        // lea.martin is a signed-in account, lea.martin2 a group: users.get does not know a group, users.insert does.
        val first = create("lea.martin@asso-test.example") as WorkspaceCreateOutcome.Refused
        assertEquals(DirectoryError.TAKEN, first.error)
        assertEquals("lea.martin2@asso-test.example", first.suggestion)
        val second = create("lea.martin2@asso-test.example", suggestFrom = "lea.martin@asso-test.example", suggestAfter = 2) as WorkspaceCreateOutcome.Refused
        assertEquals(DirectoryError.TAKEN, second.error)
        assertEquals("lea.martin3@asso-test.example", second.suggestion)
        assertTrue(create("lea.martin3@asso-test.example") is WorkspaceCreateOutcome.Done)
        // An alias is taken too.
        assertEquals(DirectoryError.TAKEN, (create("lea@asso-test.example", id = "p2") as WorkspaceCreateOutcome.Refused).error)
    }

    @Test
    fun aLostAnswerIsFoundAgainAndAttached() = runBlocking {
        // Google creates the account, the answer never comes back.
        http = WorkspaceHttp { method, url, body ->
            val reply = simulation.http.send(method, url, body)
            if (method == "POST" && url == DIRECTORY_USERS_URL) HttpReply(0, "") else reply
        }
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null), create())
        assertNull(cards["p1"])
        http = simulation.http
        assertEquals(WorkspaceCreateOutcome.AlreadyThere("zoe.blanc@asso-test.example"), create())
        val attached = actions.attach(person(), "zoe.blanc@asso-test.example", "zoe@gmail.com", listOf("benevoles@asso-test.example")) { "Bienvenue $it" }
        assertEquals(WorkspaceCreateOutcome.Done(true, null, WorkspaceFollowUp(groupsAdded = listOf("benevoles@asso-test.example"))), attached)
        assertEquals(WorkspaceState.MAIL_SENT, cards["p1"]?.state)
        // Another card with the same address is not offered the account.
        cards.remove("p2")
        assertTrue(create(id = "p2", personal = "autre@gmail.com") is WorkspaceCreateOutcome.Refused)
    }

    @Test
    fun anAccountFromAnotherDayIsNotTakenForALostAnswer() = runBlocking {
        create()
        clock += 25L * 60 * 60 * 1000
        // The same person on a new card, a day later: the account is no lost answer any more.
        val outcome = create(id = "p2") as WorkspaceCreateOutcome.Refused
        assertEquals(DirectoryError.TAKEN, outcome.error)
        assertEquals("zoe.blanc2@asso-test.example", outcome.suggestion)
    }

    @Test
    fun anUnusedRecentSeedAccountWithThisCardsAddressCanBeAttached() = runBlocking {
        val outcome = actions.create(person(), "Nina", "Roux", "nina.roux@asso-test.example", "nina@gmail.com") { "Bienvenue $it" }
        assertEquals(WorkspaceCreateOutcome.AlreadyThere("nina.roux@asso-test.example"), outcome)
    }

    @Test
    fun resendGivesANewPasswordUntilTheFirstSignIn() = runBlocking {
        create()
        mails.clear()
        assertEquals(WorkspaceCreateOutcome.Done(true, null), actions.resend(person(), "zoe@gmail.com") { "Bienvenue $it" })
        assertEquals(listOf("zoe@gmail.com"), mails)
        assertTrue(logLines.contains("users.update 200"))
        // The personal address changed on the card: the mail would go elsewhere.
        assertEquals(
            WorkspaceCreateOutcome.NotResettable(NotResettableReason.OTHER_ADDRESS),
            actions.resend(person(), "pirate@gmail.com") { "x" },
        )
        simulation.markSignedIn("zoe.blanc@asso-test.example")
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.SIGNED_IN), actions.resend(person(), "zoe@gmail.com") { "x" })
    }

    @Test
    fun anAdminAccountIsNeverReset() = runBlocking {
        val card = WorkspaceAccount(WorkspaceState.MAIL_SENT, "admin@asso-test.example", clock, clock)
        assertEquals(
            WorkspaceCreateOutcome.NotResettable(NotResettableReason.ADMIN),
            actions.resend(person("p9", card), "ada@gmail.com") { "x" },
        )
        assertFalse(logLines.contains("users.update 200"))
    }

    // endregion

    // region Steps after the account and « Terminer »

    @Test
    fun aGroupThatFailsThenWorksIsFinishedLater() = runBlocking {
        switch(""""flakyGroups": {"benevoles@asso-test.example": 3}""")
        val outcome = create(extras = WorkspaceExtras(groups = listOf("benevoles@asso-test.example", "accueil@asso-test.example"))) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(groupsAdded = listOf("accueil@asso-test.example"), groupsLeft = listOf("benevoles@asso-test.example")), outcome.followUp)
        assertEquals(listOf("benevoles@asso-test.example"), cards["p1"]?.pendingGroups)
        // « Terminer »: the third failure, then it works.
        val finished = actions.finish(person()) as WorkspaceCreateOutcome.Finished
        assertEquals(WorkspaceFollowUp(groupsAdded = listOf("benevoles@asso-test.example")), finished.followUp)
        assertEquals(emptyList(), cards["p1"]?.pendingGroups)
        assertEquals(WorkspaceState.MAIL_SENT, cards["p1"]?.state)
    }

    @Test
    fun aGroupGoogleNoLongerHasIsDropped() = runBlocking {
        val outcome = create(extras = WorkspaceExtras(groups = listOf("disparu@asso-test.example", "benevoles@asso-test.example"))) as WorkspaceCreateOutcome.Done
        assertEquals(
            WorkspaceFollowUp(groupsAdded = listOf("benevoles@asso-test.example"), groupsGone = listOf("disparu@asso-test.example")),
            outcome.followUp,
        )
    }

    @Test
    fun aFailingPhotoIsLeftThenFinished() = runBlocking {
        photo = WorkspacePhoto.Image(jpeg)
        switch(""""photo": "fail"""")
        val outcome = create(extras = WorkspaceExtras(photo = true)) as WorkspaceCreateOutcome.Done
        assertEquals(PhotoOutcome.LEFT, outcome.followUp.photo)
        assertTrue(cards["p1"]!!.pendingPhoto)
        switch("")
        val finished = actions.finish(person()) as WorkspaceCreateOutcome.Finished
        assertEquals(PhotoOutcome.ADDED, finished.followUp.photo)
        assertFalse(cards["p1"]!!.pendingPhoto)
    }

    @Test
    fun aRefusedPhotoIsDroppedAndAPhotoAfterASignInIsNotPut() = runBlocking {
        photo = WorkspacePhoto.Image(jpeg)
        switch(""""photo": "refused"""")
        // Right after the creation a refusal may only be Google being late: left, tried again by « Terminer ».
        assertEquals(PhotoOutcome.LEFT, (create(extras = WorkspaceExtras(photo = true)) as WorkspaceCreateOutcome.Done).followUp.photo)
        assertTrue(cards["p1"]!!.pendingPhoto)
        clock += 60L * 60 * 1000
        assertEquals(PhotoOutcome.DROPPED, (actions.finish(person()) as WorkspaceCreateOutcome.Finished).followUp.photo)
        assertFalse(cards["p1"]!!.pendingPhoto)
        switch(""""photo": "fail"""")
        assertEquals(PhotoOutcome.LEFT, (create("eva.noir@asso-test.example", WorkspaceExtras(photo = true), id = "p2") as WorkspaceCreateOutcome.Done).followUp.photo)
        switch("")
        simulation.markSignedIn("eva.noir@asso-test.example")
        assertEquals(PhotoOutcome.SIGNED_IN, (actions.finish(person("p2")) as WorkspaceCreateOutcome.Finished).followUp.photo)
    }

    @Test
    fun aMissingGroupsConsentKeepsTheGroupsToDo() = runBlocking {
        photo = WorkspacePhoto.Image(jpeg)
        switch(""""groupsConsentMissing": true""")
        val groups = listOf("benevoles@asso-test.example", "accueil@asso-test.example")
        val outcome = create(extras = WorkspaceExtras(groups = groups, photo = true)) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(groupsLeft = groups, photo = PhotoOutcome.ADDED, needsConsent = true), outcome.followUp)
        assertEquals(DirectoryResult.Failed(DirectoryError.NO_CONSENT, 403), directory.listGroups())
        assertEquals(DirectoryResult.Failed(DirectoryError.NO_CONSENT, 403), directory.listOrgUnits())
        switch("")
        assertEquals(WorkspaceFollowUp(groupsAdded = groups), (actions.finish(person()) as WorkspaceCreateOutcome.Finished).followUp)
    }

    @Test
    fun cardDetailsGoogleRefusesAreDroppedNotTheAccount() = runBlocking {
        switch(""""refuseCardDetails": true""")
        val outcome = create(extras = WorkspaceExtras(phone = "079 123 45 67", recoveryPhone = "+41791234567")) as WorkspaceCreateOutcome.Done
        assertTrue(outcome.followUp.detailsDropped)
        assertFalse("+41791234567" in store.state!!)
    }

    // endregion

    // region Each switch

    @Test
    fun eachFailureSwitchGivesGooglesError() = runBlocking {
        val cases = listOf(
            "\"licencesExhausted\": true" to WorkspaceCreateOutcome.Refused(DirectoryError.LICENSES, 412, null),
            "\"notAdmin\": true" to WorkspaceCreateOutcome.Refused(DirectoryError.NOT_ADMIN, 403, null),
            "\"apiDisabled\": true" to WorkspaceCreateOutcome.Refused(DirectoryError.API_DISABLED, 403, null),
            "\"rateLimit\": true" to WorkspaceCreateOutcome.Refused(DirectoryError.BUSY, 429, null),
            "\"networkDown\": true" to WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null),
        )
        cases.forEach { (switches, expected) ->
            switch(switches)
            assertEquals(expected, create(), switches)
            assertNull(cards["p1"], switches)
        }
        switch("")
        assertTrue(create() is WorkspaceCreateOutcome.Done)
    }

    @Test
    fun aRateLimitOnlyHitsWrites() = runBlocking {
        create()
        switch("\"rateLimit\": true")
        assertTrue(directory.get("zoe.blanc@asso-test.example") is DirectoryResult.Ok)
        assertEquals(MemberResult.Failed(DirectoryError.BUSY, 429), directory.addMember("benevoles@asso-test.example", "zoe.blanc@asso-test.example"))
    }

    @Test
    fun slowAnswersWaitBeforeAnswering() = runBlocking {
        switch("\"slowMs\": 2500")
        directory.listOrgUnits()
        assertEquals(listOf(2500L), paused)
    }

    @Test
    fun theUnitAndTheDomainAreCheckedLikeGoogle() = runBlocking {
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.ORG_UNIT, 400, null), create(extras = WorkspaceExtras(orgUnitPath = "/Inconnue")))
        // A domain the app does not hold as verified is refused before Google is asked.
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.DOMAIN, 0, null), create("zoe@autre-asso.ch"))
        // The unit is matched as Google does, whatever its case.
        assertTrue(create(extras = WorkspaceExtras(orgUnitPath = "/staff")) is WorkspaceCreateOutcome.Done)
        assertTrue("\"orgUnitPath\": \"/Staff\"" in store.state!!)
    }

    @Test
    fun theListsComeLikeGooglesPages() = runBlocking {
        val many = (1..13).joinToString(",") { """{"email": "g$it@asso-test.example", "name": "Groupe $it"}""" }
        store.scenario = """{"domains": ["asso-test.example"], "groupsPageSize": 5, "groups": [$many], "orgUnits": [{"path": "/Staff"}, {"path": "/Bénévoles", "name": "Bénévoles"}]}"""
        val groups = (directory.listGroups() as DirectoryResult.Ok).value
        assertEquals((1..13).map { WorkspaceGroup("g$it@asso-test.example", "Groupe $it") }, groups)
        assertEquals(3, logLines.count { it == "groups.list 200" })
        assertEquals(
            listOf(WorkspaceOrgUnit("/", ""), WorkspaceOrgUnit("/Bénévoles", "Bénévoles"), WorkspaceOrgUnit("/Staff", "Staff")),
            (directory.listOrgUnits() as DirectoryResult.Ok).value,
        )
    }

    @Test
    fun theConsentIsAnsweredByTheScenario() {
        assertEquals(WorkspaceConsent.FULL, workspaceConsent(simulation.grantedScopes()))
        switch("", extra = ""","consent": "none", "consentAnswer": "accounts_only"""")
        assertEquals(WorkspaceConsent.NONE, workspaceConsent(simulation.grantedScopes()))
        assertTrue(simulation.requestConsent())
        assertEquals(WorkspaceConsent.ACCOUNTS_ONLY, workspaceConsent(simulation.grantedScopes()))
        switch("", extra = ""","consent": "none", "consentAnswer": "full"""")
        assertTrue(simulation.requestConsent())
        assertEquals(WorkspaceConsent.FULL, workspaceConsent(simulation.grantedScopes()))
        store.state = null
        switch("", extra = ""","consent": "none", "consentAnswer": "denied"""")
        assertFalse(simulation.requestConsent())
        assertEquals(WorkspaceConsent.NONE, workspaceConsent(simulation.grantedScopes()))
    }

    @Test
    fun theMailModeComesFromTheScenario() {
        assertEquals(SimulatedMail.SIMULATED, simulation.mail())
        switch("", extra = ""","mail": "real"""")
        assertEquals(SimulatedMail.REAL, simulation.mail())
        switch("", extra = ""","mail": "fail"""")
        assertEquals(SimulatedMail.FAIL, simulation.mail())
    }

    @Test
    fun anUnreadableScenarioAnswersNothingAndSendsNoMail() = runBlocking {
        store.scenario = "{ pas du json"
        assertNull(simulation.scenario())
        assertEquals(SimulatedMail.SIMULATED, simulation.mail())
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null), create())
        assertEquals(emptySet(), simulation.grantedScopes())
    }

    @Test
    fun onlyTheAppsOwnCallsAreAnswered() = runBlocking {
        assertEquals(0, simulation.http.send("DELETE", "$DIRECTORY_USERS_URL/marc.dupont%40asso-test.example", null).status)
        assertEquals(0, simulation.http.send("GET", "https://example.com/users", null).status)
    }

    @Test
    fun commentsAreDroppedButNotInsideStrings() {
        val scenario = parseSimulationScenario(
            """
            // En tête
            {"domains": ["asso-test.example"], // après une valeur
             "groups": [{"email": "web@asso-test.example", "name": "Site https://asso-test.example \"//\" fin"}]}
            """.trimIndent(),
        )
        assertEquals(listOf("asso-test.example"), scenario?.domains)
        assertEquals("Site https://asso-test.example \"//\" fin", scenario?.groups?.single()?.name)
    }

    @Test
    fun theExampleInDocsIsAValidScenario() {
        val example = listOf(File("../docs/fake-workspace.example.json"), File("docs/fake-workspace.example.json")).firstOrNull { it.isFile }
        assertNotNull(example, "docs/fake-workspace.example.json")
        val scenario = assertNotNull(parseSimulationScenario(example.readText()))
        assertEquals(listOf("asso-test.example"), scenario.domains)
        assertTrue(scenario.groups.size >= 12)
        assertEquals(com.eventmanager.app.onboarding.workspace.SimulationSwitches(), scenario.switches.copy(flakyGroups = emptyMap()))
        assertTrue(scenario.users.any { it.signedIn } && scenario.users.any { it.admin } && scenario.users.any { !it.signedIn && it.createdHoursAgo < 24 })
    }

    // endregion

    // region The switches added for the review's cases

    @Test
    fun theLostAnswerSwitchCreatesTheAccountWithoutAnAnswer() = runBlocking {
        switch(""""loseInsertAnswer": true""")
        assertEquals(WorkspaceCreateOutcome.Refused(DirectoryError.NETWORK, 0, null), create(personal = ""))
        assertNull(cards["p1"])
        assertTrue(simulation.neverSignedIn("zoe.blanc@asso-test.example"))
        switch("")
        // A card without a personal address: found again by the name.
        assertEquals(WorkspaceCreateOutcome.AlreadyThere("zoe.blanc@asso-test.example"), create(personal = ""))
    }

    @Test
    fun aGroupAlwaysRefusedLeavesOnlyItselfAndCanBeIgnored() = runBlocking {
        switch(""""refusedGroups": ["benevoles@asso-test.example"]""")
        val groups = listOf("benevoles@asso-test.example", "accueil@asso-test.example")
        val outcome = create(extras = WorkspaceExtras(groups = groups)) as WorkspaceCreateOutcome.Done
        assertEquals(WorkspaceFollowUp(groupsAdded = listOf("accueil@asso-test.example"), groupsLeft = listOf("benevoles@asso-test.example")), outcome.followUp)
        assertEquals(1, logLines.count { it == "members.insert 403" })
        assertEquals(listOf("benevoles@asso-test.example"), cards["p1"]!!.pendingGroups)
        assertTrue(actions.dismissPending(person()))
        assertTrue(cards["p1"]!!.pendingGroups.isEmpty())
    }

    @Test
    fun adminFlagsLeftOutStopEveryNewPassword() = runBlocking {
        switch(""""omitAdminFlags": true""")
        assertTrue(create() is WorkspaceCreateOutcome.Done)
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.ROLE_UNKNOWN), actions.resend(person(), "zoe@gmail.com") { "Bienvenue $it" })
        assertEquals(listOf("zoe@gmail.com"), mails)
    }

    @Test
    fun aNewAccountGoogleDoesNotShowYetKeepsItsGroupsForLater() = runBlocking {
        switch(""""lateAccountSeconds": 30""")
        val groups = listOf("benevoles@asso-test.example")
        val outcome = create(extras = WorkspaceExtras(groups = groups)) as WorkspaceCreateOutcome.Done
        assertEquals(groups, outcome.followUp.groupsLeft)
        assertEquals(groups, cards["p1"]!!.pendingGroups)
        // Right after, « Terminer » is told Google is late, not that the account is gone.
        assertEquals(WorkspaceCreateOutcome.NotResettable(NotResettableReason.NOT_YET), actions.finish(person()))
        clock += 60_000L
        assertEquals(WorkspaceFollowUp(groupsAdded = groups), (actions.finish(person()) as WorkspaceCreateOutcome.Finished).followUp)
    }

    @Test
    fun aConsentTakenBackMidWayKeepsTheRestAndAsksAgain() = runBlocking {
        switch(""""revokeConsentAfterInsert": true""")
        val groups = listOf("benevoles@asso-test.example")
        val outcome = create(extras = WorkspaceExtras(groups = groups)) as WorkspaceCreateOutcome.Done
        assertTrue(outcome.mailSent)
        assertEquals(WorkspaceFollowUp(groupsLeft = groups, needsConsent = true), outcome.followUp)
        assertEquals(WorkspaceConsent.NONE, workspaceConsent(simulation.grantedScopes()))
        assertTrue(simulation.requestConsent())
        assertEquals(WorkspaceFollowUp(groupsAdded = groups), (actions.finish(person()) as WorkspaceCreateOutcome.Finished).followUp)
    }

    @Test
    fun theDefaultsOfASimulationStayInItsOwnFile() {
        assertNull(simulation.defaultGroups())
        assertNull(simulation.defaultOrgUnit())
        simulation.setDefaultGroups(listOf(WorkspaceGroup("benevoles@asso-test.example", "Bénévoles")))
        simulation.setDefaultOrgUnit("/Staff")
        val again = WorkspaceSimulation(store, now = { clock })
        assertEquals(listOf(WorkspaceGroup("benevoles@asso-test.example", "Bénévoles")), again.defaultGroups())
        assertEquals("/Staff", again.defaultOrgUnit())
        assertEquals("admin@asso-test.example", again.adminAccount())
    }

    // endregion

    // region Only test domains (C5)

    @Test
    fun onlyReservedTestDomainsAreAccepted() {
        assertEquals(emptyList(), com.eventmanager.app.onboarding.workspace.unsafeSimulationDomains(listOf("asso-test.example", "a.test", "b.invalid", "C.EXAMPLE")))
        assertEquals(
            listOf("asso.ch", "example.com", "exampletest"),
            com.eventmanager.app.onboarding.workspace.unsafeSimulationDomains(listOf("asso.ch", "asso.example", "example.com", "exampletest")),
        )
    }

    @Test
    fun aScenarioWithARealLookingDomainCreatesNothing() = runBlocking {
        store.scenario = """{"domains": ["asso-test.example", "asso.ch"]}"""
        val user = com.eventmanager.app.onboarding.workspace.NewWorkspaceUser("zoe.blanc@asso-test.example", "Zoé", "Blanc", "Temp-Pass-1-xyz", "")
        assertEquals(DirectoryResult.Failed(DirectoryError.DOMAIN, 400), directory.insert(user))
        assertEquals(DirectoryResult.Failed(DirectoryError.DOMAIN, 400), directory.insert(user.copy(email = "zoe.blanc@asso.ch")))
        store.scenario = """{"domains": ["asso-test.example"]}"""
        assertEquals(DirectoryResult.Ok(Unit), directory.insert(user))
    }

    // endregion
}
