package com.eventmanager.app.onboarding

import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.portal.FakeGateway
import com.eventmanager.app.portal.FormOnServer
import com.eventmanager.app.portal.PortalHolderKind
import com.eventmanager.app.portal.ReviewReadiness
import com.eventmanager.app.portal.SignupFormOptions
import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val ORG = "org-a"
private const val PEOPLE = OnboardingPaths.PEOPLE
private const val CONFIG = OnboardingPaths.CONFIG

/** Records what the actions ask of the portal service; forms live in [signupForms] as the listener would show them. */
private class FakeSignupForms(private val now: () -> Long) : SignupFormsPort {
    override val signupForms = MutableStateFlow<List<SignupFormView>>(emptyList())
    override val signupFormsLoaded = MutableStateFlow(true)
    val created = mutableListOf<SignupFormOptions>()
    val cancelled = mutableListOf<String>()
    var createFails = false
    /** What a server read answers when it differs from the listener: a status, or null for a missing document. */
    val onServer = mutableMapOf<String, String?>()
    val unreadable = mutableSetOf<String>()
    private var counter = 0

    override suspend fun signupFormOnServer(formId: String): FormOnServer {
        if (formId in unreadable) return FormOnServer.Unreadable
        if (formId in onServer) return onServer[formId]?.let { FormOnServer.Present(it) } ?: FormOnServer.Absent
        return signupForms.value.firstOrNull { it.formId == formId }?.let { FormOnServer.Present(it.status) } ?: FormOnServer.Absent
    }

    override suspend fun createSignupForm(holderType: PortalHolderKind, venueName: String, options: SignupFormOptions): VolunteerSignupForm? {
        assertEquals(PortalHolderKind.VOLUNTEER, holderType)
        created += options
        if (createFails) return null
        val t = now()
        val form = VolunteerSignupForm(
            formId = "new-${++counter}",
            orgId = ORG,
            createdAt = t,
            expiresAtMillis = t + VolunteerSignupForm.VALIDITY_MILLIS,
            photosEnabled = true,
            reviewRequired = options.reviewRequired,
            onboardingPersonId = options.onboardingPersonId,
        )
        signupForms.value = signupForms.value + view(form.formId, VolunteerSignupForm.STATUS_OPEN, options.onboardingPersonId)
        return form
    }

    /** As the real service: only an OPEN form is cancelled, then removed. */
    override suspend fun cancelSignupForm(formId: String): Boolean {
        cancelled += formId
        val form = signupForms.value.firstOrNull { it.formId == formId } ?: return false
        if (form.status != VolunteerSignupForm.STATUS_OPEN) return false
        signupForms.value = signupForms.value.filterNot { it.formId == formId }
        return true
    }

    fun put(formId: String, status: String, personId: String = "p1") {
        signupForms.value = signupForms.value.filterNot { it.formId == formId } + view(formId, status, personId)
    }

    fun view(formId: String, status: String, personId: String) = SignupFormView(
        formId = formId, status = status, guest = false, createdAt = 1L, expiresAtMillis = now() + VolunteerSignupForm.VALIDITY_MILLIS,
        submittedAt = 0L, reviewedAt = 0L, refusedAt = 0L, reviewRequired = false, onboardingPersonId = personId,
        prefill = emptyMap(), uid = "", email = "", firstName = "", lastName = "", phone = "", dateOfBirth = "",
        gender = "", photoPath = "",
    )
}

class OnboardingAccountActionsTest {
    private val names = OnboardingDefaultNames(
        columns = listOf("Nouveaux", "Contactés", "En cours", "Comptes", "Intégrés"),
        checks = listOf("Visite", "Formation"),
        firstName = "Prénom",
        lastName = "Nom",
        email = "E-mail",
        phone = "Téléphone",
    )
    private val now = 5_000_000L

    private class Guards {
        var canWrite = true
        var readiness = ReviewReadiness.READY
        var setting = true
        var readinessAsked = 0
        /** Runs while the readiness is checked: what another device or the person does meanwhile. */
        var meanwhile: (suspend () -> Unit)? = null
    }

    private fun card(id: String, account: OnboardingAccount = OnboardingAccount(), email: String = "") = OnboardingPerson(
        id = id,
        status = OnboardingStatus.ACTIVE,
        columnId = "c_new",
        order = 0.0,
        seen = false,
        createdAt = 500L,
        archivedAt = 0L,
        lastModified = 500L,
        source = OnboardingSource(OnboardingSourceKind.MANUAL, "", 0L),
        fields = mapOf("f_first" to "Léa", "f_email" to email),
        edited = emptySet(),
        checks = emptyMap(),
        note = "",
        account = account,
    )

    private suspend fun started(gateway: FakeGateway, vararg cards: OnboardingPerson): OnboardingService {
        cards.forEach { gateway.docs["$PEOPLE/${it.id}"] = personToMap(it) }
        gateway.docs["$CONFIG/${OnboardingPaths.BOARD}"] = boardToMap(defaultBoard(names), 1L)
        gateway.docs["$CONFIG/${OnboardingPaths.FIELDS}"] = fieldsToMap(defaultFields(names), 1L)
        val service = OnboardingService(ORG, gateway, clock = { now }, newId = { "n1" }, actor = { "Leo" })
        service.start()
        gateway.push(PEOPLE)
        gateway.push(CONFIG)
        // Every card write shows up at once, as the listener would bring it back.
        gateway.afterWrite = { key -> if (key.startsWith("$PEOPLE/")) gateway.push(PEOPLE) }
        return service
    }

    private fun actions(service: OnboardingService, forms: FakeSignupForms, guards: Guards) = OnboardingAccountActions(
        service = service,
        forms = forms,
        canWrite = { guards.canWrite },
        readiness = {
            guards.readinessAsked++
            guards.meanwhile?.let { guards.meanwhile = null; it() }
            guards.readiness
        },
        reviewSetting = { guards.setting },
        now = { now },
    )

    private fun FakeGateway.account(id: String): OnboardingAccount = personFromMap(id, docs["$PEOPLE/$id"]!!)!!.account

    private fun sent(formId: String, uid: String = "") = OnboardingAccount(OnboardingAccountState.FORM_SENT, formId, "", now - 1_000L, uid)

    private fun volunteer(id: String, email: String, portalUid: String, org: String = ORG) = Volunteer(
        id = id, name = "Léa", lastNameAbbreviation = "M", email = email, phoneNumber = "", firebaseOrgId = org, portalUid = portalUid,
    )

    @Test
    fun sendingCreatesTheFormThenMarksTheCard() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(gateway, card("p1"))
        val forms = FakeSignupForms { now }
        val guards = Guards()

        val result = actions(service, forms, guards).sendForm("p1", mapOf("firstName" to "Léa"))

        val sentResult = assertIs<SendFormResult.Sent>(result)
        assertTrue(sentResult.reviewRequired)
        assertEquals(listOf(SignupFormOptions(true, mapOf("firstName" to "Léa"), "p1")), forms.created)
        assertEquals(OnboardingAccount(OnboardingAccountState.FORM_SENT, sentResult.form.formId, "", now, ""), gateway.account("p1"))
        assertTrue(forms.cancelled.isEmpty())
    }

    @Test
    fun validationIsAskedOnlyWhenReady() = runBlocking<Unit> {
        val cases = listOf(
            ReviewReadiness.UNKNOWN to true,
            ReviewReadiness.SITE_OUTDATED to true,
            ReviewReadiness.RULES_OUTDATED to true,
            ReviewReadiness.READY to false,
        )
        for ((readiness, setting) in cases) {
            val gateway = FakeGateway()
            val service = started(gateway, card("p1"))
            val forms = FakeSignupForms { now }
            val guards = Guards().apply { this.readiness = readiness; this.setting = setting }

            val result = assertIs<SendFormResult.Sent>(actions(service, forms, guards).sendForm("p1", emptyMap()))

            assertFalse(result.reviewRequired, "$readiness, setting $setting")
            assertFalse(forms.created.single().reviewRequired, "$readiness, setting $setting")
            service.stop()
        }
    }

    @Test
    fun anOldSiteGetsNoPrefill() = runBlocking<Unit> {
        val prefill = mapOf("firstName" to "Léa", "email" to "lea@example.org")
        // The setting off does not spare the check when something would be prefilled.
        for (setting in listOf(true, false)) {
            val gateway = FakeGateway()
            val service = started(gateway, card("p1"))
            val forms = FakeSignupForms { now }
            val guards = Guards().apply { readiness = ReviewReadiness.SITE_OUTDATED; this.setting = setting }

            assertIs<SendFormResult.Sent>(actions(service, forms, guards).sendForm("p1", prefill))

            assertEquals(SignupFormOptions(false, emptyMap(), "p1"), forms.created.single(), "setting $setting")
            service.stop()
        }
        // Any other answer keeps it.
        for (readiness in listOf(ReviewReadiness.UNKNOWN, ReviewReadiness.RULES_OUTDATED, ReviewReadiness.READY)) {
            val gateway = FakeGateway()
            val service = started(gateway, card("p1"))
            val forms = FakeSignupForms { now }
            val guards = Guards().apply { this.readiness = readiness }

            assertIs<SendFormResult.Sent>(actions(service, forms, guards).sendForm("p1", prefill))

            assertEquals(prefill, forms.created.single().prefill, "$readiness")
            service.stop()
        }
    }

    @Test
    fun aCardThatCannotBeSavedLeavesNoFormBehind() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(gateway, card("p1"))
        val forms = FakeSignupForms { now }
        gateway.refuseWrites = true
        gateway.claimsRefused = true

        val result = actions(service, forms, Guards()).sendForm("p1", emptyMap())

        assertEquals(SendFormResult.Failed("CARD_NOT_SAVED"), result)
        assertEquals(listOf("new-1"), forms.cancelled)
        assertTrue(forms.signupForms.value.isEmpty())
        assertEquals(OnboardingAccount(), gateway.account("p1"))
    }

    @Test
    fun sendingAgainCancelsTheOldLink() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(gateway, card("p1", sent("old")))
        val forms = FakeSignupForms { now }.apply { put("old", VolunteerSignupForm.STATUS_OPEN) }

        val result = assertIs<SendFormResult.Sent>(actions(service, forms, Guards()).sendForm("p1", emptyMap()))

        assertEquals(listOf("old"), forms.cancelled)
        assertEquals(listOf(result.form.formId), forms.signupForms.value.map { it.formId })
        assertEquals(result.form.formId, gateway.account("p1").formId)
    }

    @Test
    fun aFormAlreadyAnsweredIsNeverReplaced() = runBlocking<Unit> {
        for (status in listOf(VolunteerSignupForm.STATUS_REVIEW, VolunteerSignupForm.STATUS_SUBMITTED, VolunteerSignupForm.STATUS_PROCESSING)) {
            val gateway = FakeGateway()
            val service = started(gateway, card("p1", sent("old")))
            val forms = FakeSignupForms { now }.apply { put("old", status) }

            val result = actions(service, forms, Guards()).sendForm("p1", emptyMap())

            assertEquals(SendFormResult.Failed("ANSWERED"), result, status)
            assertTrue(forms.created.isEmpty(), status)
            assertTrue(forms.cancelled.isEmpty(), status)
            assertEquals(sent("old"), gateway.account("p1"), status)
            service.stop()
        }
        // A form of another card with the same status says nothing about this one.
        val gateway = FakeGateway()
        val service = started(gateway, card("p1", sent("old")))
        val forms = FakeSignupForms { now }.apply { put("other", VolunteerSignupForm.STATUS_REVIEW, "p2") }
        assertIs<SendFormResult.Sent>(actions(service, forms, Guards()).sendForm("p1", emptyMap()))
    }

    @Test
    fun twoAdminsSendingAtOnceLeaveOneFormOnTheCard() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(gateway, card("p1"))
        val forms = FakeSignupForms { now }
        val first = Guards()
        // The other admin presses the button while this one waits for the readiness check.
        first.meanwhile = {
            assertIs<SendFormResult.Sent>(actions(service, forms, Guards()).sendForm("p1", emptyMap()))
        }

        val result = actions(service, forms, first).sendForm("p1", emptyMap())

        assertEquals(SendFormResult.Failed("UNAVAILABLE"), result)
        assertEquals("new-1", gateway.account("p1").formId)
        assertEquals(listOf("new-1"), forms.signupForms.value.map { it.formId })
        assertEquals(listOf("new-2"), forms.cancelled)
    }

    @Test
    fun anAnswerArrivingDuringAResendKeepsTheCardOnIt() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(gateway, card("p1", sent("old")))
        val forms = FakeSignupForms { now }.apply { put("old", VolunteerSignupForm.STATUS_OPEN) }
        // The person sends the form while this device still sees it OPEN.
        val guards = Guards().apply { meanwhile = { forms.put("old", VolunteerSignupForm.STATUS_REVIEW) } }

        val result = actions(service, forms, guards).sendForm("p1", emptyMap())

        assertEquals(SendFormResult.Failed("ANSWERED"), result)
        assertEquals(sent("old"), gateway.account("p1"))
        assertEquals(listOf("old", "new-1"), forms.cancelled)
        assertEquals(listOf("old"), forms.signupForms.value.map { it.formId })
    }

    @Test
    fun aFormStillOnTheServerIsNotRepairedAway() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(
            gateway,
            card("p1", sent("f1", uid = "uid-1")),
            card("p2", sent("f2", uid = "uid-2")),
            card("p3", sent("f3", uid = "uid-3")),
        )
        // The listener serves a snapshot without any of the three forms.
        val forms = FakeSignupForms { now }.apply {
            onServer["f1"] = VolunteerSignupForm.STATUS_REVIEW
            unreadable += "f2"
        }
        val volunteers = listOf(volunteer("v1", "a@example.org", "uid-1"), volunteer("v2", "b@example.org", "uid-2"), volunteer("v3", "c@example.org", "uid-3"))

        assertEquals(1, actions(service, forms, Guards()).reconcile(volunteers))
        assertEquals(sent("f1", uid = "uid-1"), gateway.account("p1"))
        assertEquals(sent("f2", uid = "uid-2"), gateway.account("p2"))
        assertEquals(OnboardingAccount(OnboardingAccountState.ACTIVE, "f3", "v3", now, "uid-3"), gateway.account("p3"))
    }

    @Test
    fun nothingIsSentWhileWritingIsOff() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val active = OnboardingAccount(OnboardingAccountState.ACTIVE, "f", "vol-1", 1L, "")
        val service = started(gateway, card("p1"), card("p2", active))
        val forms = FakeSignupForms { now }
        val guards = Guards().apply { canWrite = false }
        val actions = actions(service, forms, guards)

        assertEquals(SendFormResult.Failed("UNAVAILABLE"), actions.sendForm("p1", emptyMap()))
        guards.canWrite = true
        assertEquals(SendFormResult.Failed("UNAVAILABLE"), actions.sendForm("ghost", emptyMap()))
        assertEquals(SendFormResult.Failed("UNAVAILABLE"), actions.sendForm("p2", emptyMap()))
        forms.signupFormsLoaded.value = false
        assertEquals(SendFormResult.Failed("UNAVAILABLE"), actions.sendForm("p1", emptyMap()))

        assertTrue(forms.created.isEmpty())
        assertTrue(gateway.payloads.none { it.first.startsWith("$PEOPLE/") })
    }

    @Test
    fun cancellingPutsTheCardBackToNone() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(gateway, card("p1", sent("f1")), card("p2", sent("f2")))
        val forms = FakeSignupForms { now }.apply {
            put("f1", VolunteerSignupForm.STATUS_OPEN)
            put("f2", VolunteerSignupForm.STATUS_REVIEW, "p2")
        }
        val actions = actions(service, forms, Guards())

        assertTrue(actions.cancelForm("p1"))
        assertEquals(listOf("f1"), forms.cancelled)
        assertEquals(OnboardingAccountState.NONE, gateway.account("p1").state)
        assertEquals("", gateway.account("p1").formId)

        // Answered meanwhile: nothing is written.
        assertFalse(actions.cancelForm("p2"))
        assertEquals(sent("f2"), gateway.account("p2"))
    }

    @Test
    fun creatingByHandMarksTheCardAndCancelsTheOpenForm() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(gateway, card("p1", sent("f1", uid = "u1")), card("p2"))
        val forms = FakeSignupForms { now }.apply { put("f1", VolunteerSignupForm.STATUS_OPEN) }
        val actions = actions(service, forms, Guards())

        assertTrue(actions.markCreatedByHand("p1", "vol-1"))
        assertEquals(OnboardingAccount(OnboardingAccountState.ACTIVE, "f1", "vol-1", now, "u1"), gateway.account("p1"))
        assertEquals(listOf("f1"), forms.cancelled)

        // A card that never had a form: no cancel.
        assertTrue(actions.linkToVolunteer("p2", "vol-2"))
        assertEquals(OnboardingAccount(OnboardingAccountState.ACTIVE, "", "vol-2", now, ""), gateway.account("p2"))
        assertEquals(listOf("f1"), forms.cancelled)
    }

    @Test
    fun aPendingRequestBlocksLinkingAndCreatingByHand() = runBlocking<Unit> {
        for (status in listOf(VolunteerSignupForm.STATUS_REVIEW, VolunteerSignupForm.STATUS_SUBMITTED, VolunteerSignupForm.STATUS_PROCESSING)) {
            val gateway = FakeGateway()
            val service = started(gateway, card("p1", sent("f1")))
            val forms = FakeSignupForms { now }.apply { put("f1", status) }
            val actions = actions(service, forms, Guards())

            assertFalse(actions.markCreatedByHand("p1", "vol-1"), status)
            assertFalse(actions.linkToVolunteer("p1", "vol-1"), status)
            assertEquals(sent("f1"), gateway.account("p1"), status)
            assertTrue(forms.cancelled.isEmpty(), status)
            service.stop()
        }
    }

    @Test
    fun aCardWhoseFormIsGoneFindsItsVolunteerByUid() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(gateway, card("p1", sent("f1", uid = "uid-9"), email = "other@example.org"))
        val forms = FakeSignupForms { now }
        val volunteers = listOf(volunteer("v-mail", "other@example.org", "uid-1"), volunteer("v-uid", "lea@example.org", "uid-9"))

        assertEquals(1, actions(service, forms, Guards()).reconcile(volunteers))
        assertEquals(OnboardingAccount(OnboardingAccountState.ACTIVE, "f1", "v-uid", now, "uid-9"), gateway.account("p1"))
    }

    @Test
    fun aCardWhoseFormIsGoneFindsItsVolunteerByEmail() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(
            gateway,
            card("p1", sent("f1"), email = " Lea@Example.org "),
            card("p2", sent("f2"), email = "tom@example.org"),
            card("p3", sent("f3"), email = "ana@example.org"),
        )
        val forms = FakeSignupForms { now }
        val volunteers = listOf(
            volunteer("v-lea", "lea@example.org", "uid-1"),
            // No account behind it: not the one who registered.
            volunteer("v-tom", "tom@example.org", ""),
            // Another organisation.
            volunteer("v-ana", "ana@example.org", "uid-3", org = "org-b"),
        )

        assertEquals(1, actions(service, forms, Guards()).reconcile(volunteers))
        assertEquals(OnboardingAccount(OnboardingAccountState.ACTIVE, "f1", "v-lea", now, ""), gateway.account("p1"))
        assertEquals(sent("f2"), gateway.account("p2"))
        assertEquals(sent("f3"), gateway.account("p3"))
    }

    @Test
    fun nothingIsRepairedBeforeTheFormsAreLoaded() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = started(gateway, card("p1", sent("f1", uid = "uid-9")), card("p2", OnboardingAccount(OnboardingAccountState.FORM_SENT, "", "", 1L, "uid-9")))
        val forms = FakeSignupForms { now }.apply { signupFormsLoaded.value = false }
        val guards = Guards()
        val actions = actions(service, forms, guards)
        val volunteers = listOf(volunteer("v1", "lea@example.org", "uid-9"))

        assertEquals(0, actions.reconcile(volunteers))
        forms.signupFormsLoaded.value = true
        guards.canWrite = false
        assertEquals(0, actions.reconcile(volunteers))
        assertEquals(sent("f1", uid = "uid-9"), gateway.account("p1"))

        // A card with no stored form id is never touched, even once everything allows a repair.
        guards.canWrite = true
        assertEquals(1, actions.reconcile(volunteers))
        assertEquals(OnboardingAccountState.FORM_SENT, gateway.account("p2").state)
    }

    @Test
    fun anActiveCardIsNeverTouchedByTheRepair() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val active = OnboardingAccount(OnboardingAccountState.ACTIVE, "f1", "vol-old", 1L, "uid-9")
        val refused = OnboardingAccount(OnboardingAccountState.REFUSED, "f2", "", 1L, "uid-9")
        val service = started(gateway, card("p1", active), card("p2", refused), card("p3", sent("f3", uid = "uid-9")))
        val forms = FakeSignupForms { now }.apply { put("f3", VolunteerSignupForm.STATUS_OPEN, "p3") }
        val volunteers = listOf(volunteer("v1", "lea@example.org", "uid-9"))

        assertEquals(0, actions(service, forms, Guards()).reconcile(volunteers))
        assertEquals(active, gateway.account("p1"))
        assertEquals(refused, gateway.account("p2"))
        assertEquals(sent("f3", uid = "uid-9"), gateway.account("p3"))
        assertTrue(gateway.payloads.none { it.first.startsWith("$PEOPLE/") })
    }
}
