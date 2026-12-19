package com.eventmanager.app.onboarding

import com.eventmanager.app.portal.FakeGateway
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val ORG = "org-a"
private const val CONFIG = OnboardingPaths.CONFIG
private const val SOURCE_KEY = "$CONFIG/${OnboardingPaths.SOURCE}"
private const val FIELDS_KEY = "$CONFIG/${OnboardingPaths.FIELDS}"
private const val SERVER_KEY = "$CONFIG/${OnboardingPaths.SERVER}"
private const val HOOK_PATH = "${OnboardingPaths.PRIVATE}/${OnboardingPaths.WEBHOOK}"
private const val SITE = "https://site.example"

/** The guards and outcomes the view model relies on, with a fake Firestore (the view model itself cannot be built here). */
class OnboardingAdminActionsTest {
    private val names = OnboardingDefaultNames(
        columns = listOf("Nouveaux", "Contactés", "En cours", "Comptes", "Intégrés"),
        checks = listOf("Visite", "Formation"),
        firstName = "Prénom",
        lastName = "Nom",
        email = "E-mail",
        phone = "Téléphone",
    )
    private val now = 10_000_000L
    private val oldToken = "Old".padEnd(32, 'o')
    private val newToken = "New".padEnd(32, 'n')

    private class Guards {
        var canWrite = true
        var admin = true
        val adminAsked = AtomicInteger()
    }

    private suspend fun started(gateway: FakeGateway): OnboardingService {
        val service = OnboardingService(ORG, gateway, clock = { now }, newId = { "n1" }, actor = { "Leo" })
        service.start()
        gateway.push(OnboardingPaths.PEOPLE)
        gateway.push(CONFIG)
        service.ensureDefaults(names)
        return service
    }

    private fun actions(service: OnboardingService, guards: Guards) = OnboardingAdminActions(
        service = service,
        canWrite = { guards.canWrite },
        isOrgAdmin = { guards.adminAsked.incrementAndGet(); guards.admin },
        siteOrigin = { SITE },
        now = { now },
        newToken = { newToken },
    )

    private fun FakeGateway.seedBoard() {
        docs["$CONFIG/${OnboardingPaths.BOARD}"] = boardToMap(defaultBoard(names), 1L)
    }

    private fun FakeGateway.seedHook(questions: List<OnboardingQuestion> = emptyList()) {
        seedBoard()
        docs[FIELDS_KEY] = fieldsToMap(defaultFields(names), 1L)
        docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.WEBHOOK, "hook", "", questions), 1L)
        docs[HOOK_PATH] = mapOf("schema" to 1L, "lastModified" to 1L, "token" to oldToken, "createdAt" to 1L)
    }

    private fun FakeGateway.seedLiveServer() {
        docs[SERVER_KEY] = mapOf("schema" to 1L, "lastModified" to now, "runAt" to now - 60_000L, "account" to "a@b", "hook" to true)
    }

    @Test
    fun onlyTheOrganisationAdminCreatesTheLink() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedBoard(); seedLiveServer() }
        val service = started(gateway)
        val guards = Guards().apply { admin = false }

        assertNull(actions(service, guards).create())
        assertTrue(gateway.writes.isEmpty())

        guards.admin = true
        assertEquals("$SITE/h/$ORG/$newToken", actions(service, guards).create())
        assertEquals(newToken, gateway.docs.getValue(HOOK_PATH)["token"])
    }

    @Test
    fun nothingIsWrittenUnderTheUpdateLockOrOffline() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedHook(listOf(OnboardingQuestion("spam", "Spam"))); seedLiveServer() }
        val service = started(gateway)
        val guards = Guards().apply { canWrite = false }
        val actions = actions(service, guards)

        assertNull(actions.create())
        assertEquals(HookRotation.Refused, actions.rotate(forgetQuestions = true))
        assertNull(actions.removeUnusedFields())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun theLinkIsNotCreatedWhileTheServerCannotAnswerPublicly() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedBoard() }
        val service = started(gateway)
        assertNull(actions(service, Guards()).create())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun aRotationIsToldFromTheSecretStoredAfterwards() = runBlocking<Unit> {
        // The secret is written, then the fields write fails: the new address works and is the one shown.
        val gateway = FakeGateway().apply {
            seedBoard()
            docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.WEBHOOK, "hook", "", emptyList()), 1L)
            docs[HOOK_PATH] = mapOf("schema" to 1L, "lastModified" to 1L, "token" to oldToken, "createdAt" to 1L)
            deniedPaths += FIELDS_KEY
        }
        val service = started(gateway)

        assertEquals(HookRotation.Done("$SITE/h/$ORG/$newToken"), actions(service, Guards()).rotate(forgetQuestions = false))
    }

    @Test
    fun aRefusedRotationShowsTheAddressThatStillWorks() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedHook(); deniedPaths += HOOK_PATH }
        val service = started(gateway)

        assertEquals(HookRotation.Unchanged("$SITE/h/$ORG/$oldToken"), actions(service, Guards()).rotate(forgetQuestions = false))
    }

    @Test
    fun aRotationThatCannotBeReadBackSaysSo() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedHook(); deniedPaths += HOOK_PATH; deniedReads += HOOK_PATH }
        val service = started(gateway)

        assertEquals(HookRotation.Unknown, actions(service, Guards()).rotate(forgetQuestions = false))
    }

    @Test
    fun aFailedForgettingIsReported() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedHook(listOf(OnboardingQuestion("spam", "Spam"))) }
        val service = started(gateway)
        gateway.deniedPaths += SOURCE_KEY

        assertEquals(
            HookRotation.Done("$SITE/h/$ORG/$newToken", forgetFailed = true),
            actions(service, Guards()).rotate(forgetQuestions = true),
        )
    }

    @Test
    fun theFieldSyncRunsForTheAdminAndKeepsOnlyAYes() = runBlocking<Unit> {
        val questions = listOf(OnboardingQuestion("ville", "Ville"))
        val gateway = FakeGateway().apply {
            seedBoard()
            docs[FIELDS_KEY] = fieldsToMap(defaultFields(names), 1L)
            docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "F", emptyList()), 1L)
        }
        val service = started(gateway)
        val guards = Guards().apply { admin = false }
        val job = launch { actions(service, guards).syncFieldsWhenNeeded(retryMs = 5L) }

        // A question without a field: a "no" (maybe an error) is not kept, the next change asks again.
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "F", questions), 2L)
        gateway.push(CONFIG)
        withTimeout(2_000L) { while (guards.adminAsked.get() < 1) delay(5L) }
        assertTrue(gateway.writes.isEmpty())

        guards.admin = true
        val more = questions + OnboardingQuestion("age", "Âge")
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "F", more), 3L)
        gateway.push(CONFIG)
        withTimeout(2_000L) { while (FIELDS_KEY !in gateway.writes) delay(5L) }
        assertEquals(2, guards.adminAsked.get())
        assertEquals(listOf("ville", "age"), fieldsFromMap(gateway.docs.getValue(FIELDS_KEY))!!.map { it.sourceKey }.takeLast(2))

        // The yes is kept: a later new question does not ask again.
        gateway.push(CONFIG)
        val even = more + OnboardingQuestion("taille", "Taille")
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "F", even), 4L)
        gateway.push(CONFIG)
        withTimeout(2_000L) {
            while (fieldsFromMap(gateway.docs.getValue(FIELDS_KEY))!!.none { it.sourceKey == "taille" }) delay(5L)
        }
        assertEquals(2, guards.adminAsked.get())
        job.cancel()
    }

    @Test
    fun theFieldSyncWaitsWhileItMayNotWrite() = runBlocking<Unit> {
        val gateway = FakeGateway().apply {
            seedBoard()
            docs[FIELDS_KEY] = fieldsToMap(defaultFields(names), 1L)
            docs[SOURCE_KEY] = formSourceToMap(
                OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "F", listOf(OnboardingQuestion("ville", "Ville"))),
                1L,
            )
        }
        val service = started(gateway)
        val guards = Guards().apply { canWrite = false }
        val job = launch { actions(service, guards).syncFieldsWhenNeeded(retryMs = 5L) }
        delay(60L)
        assertTrue(gateway.writes.isEmpty())
        assertEquals(0, guards.adminAsked.get())

        guards.canWrite = true
        withTimeout(2_000L) { while (FIELDS_KEY !in gateway.writes) delay(5L) }
        job.cancel()
    }

    @Test
    fun aMissingSecretIsToldApartFromAnUnreadableOne() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedHook() }
        val service = started(gateway)
        val actions = actions(service, Guards())
        assertEquals(HookAddressRead.Shown("$SITE/h/$ORG/$oldToken"), actions.address())
        gateway.docs.remove(HOOK_PATH)
        assertEquals(HookAddressRead.Absent, actions.address())
        gateway.docs[HOOK_PATH] = mapOf("schema" to 1L, "token" to "short")
        assertEquals(HookAddressRead.Absent, actions.address())
        gateway.deniedReads += HOOK_PATH
        assertEquals(HookAddressRead.Unreadable, actions.address())
        // Anyone but the organisation admin never gets it.
        gateway.deniedReads.clear()
        gateway.docs[HOOK_PATH] = mapOf("schema" to 1L, "token" to oldToken)
        assertEquals(HookAddressRead.Unreadable, actions(service, Guards().apply { admin = false }).address())
    }
}
