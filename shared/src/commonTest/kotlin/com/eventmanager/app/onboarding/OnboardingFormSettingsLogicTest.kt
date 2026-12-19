package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.GoogleFormsReader
import com.eventmanager.app.onboarding.google.GoogleSheetsReader
import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.OnboardingHttp
import com.eventmanager.app.onboarding.google.SheetRef
import com.eventmanager.app.portal.FakeGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val ORG = "org-a"
private const val PEOPLE = OnboardingPaths.PEOPLE
private const val CONFIG = OnboardingPaths.CONFIG
private const val SOURCE_KEY = "$CONFIG/${OnboardingPaths.SOURCE}"
private const val INTAKE_KEY = "$CONFIG/${OnboardingPaths.INTAKE}"
private const val FIELDS_KEY = "$CONFIG/${OnboardingPaths.FIELDS}"

/** The settings block's rules and its linking, on [FakeGateway] and [FakeOnboardingHttp]: nothing reaches Google. */
class OnboardingFormSettingsLogicTest {
    private val formId = "1AbCdEfGhIjKlMnOpQrStUvWxYz_0123456789-ab"
    private val sheetId = "1SheetSheetSheetSheetSheet_0123456789-cd"
    private val now = 1_797_084_000_000L
    private val zone = ZoneId.of("Europe/Zurich")

    private val names = OnboardingDefaultNames(
        columns = listOf("Nouveaux", "Contactés", "En cours", "Comptes", "Intégrés"),
        checks = listOf("Visite", "Formation"),
        firstName = "Prénom",
        lastName = "Nom",
        email = "E-mail",
        phone = "Téléphone",
    )

    private val formSource = OnboardingFormSource(
        OnboardingSourceKind.GOOGLE_FORMS,
        formId,
        "Bénévoles",
        listOf(OnboardingQuestion("1111aaaa", "Ton prénom"), OnboardingQuestion("2222bbbb", "Quel poste ?")),
    )

    // Choices

    @Test
    fun withoutTheRightEveryChoiceIsBlocked() {
        for (google in listOf(true, false)) {
            for (hook in listOf(null, true, false)) {
                val choices = formChoices(canEdit = false, googleSupported = google, hookAvailable = hook)
                assertTrue(choices.isNotEmpty())
                assertTrue(choices.all { it.blocked == ChoiceBlock.NOT_ADMIN }, "google=$google hook=$hook")
            }
        }
    }

    @Test
    fun onAndroidTheGoogleChoicesAreForAComputer() {
        val choices = formChoices(canEdit = true, googleSupported = false, hookAvailable = null)
        assertEquals(
            listOf(
                FormChoiceState(FormChoice.GOOGLE_FORMS, ChoiceBlock.COMPUTER_ONLY),
                FormChoiceState(FormChoice.GOOGLE_SHEETS, ChoiceBlock.COMPUTER_ONLY),
                FormChoiceState(FormChoice.CSV, null),
            ),
            choices,
        )
        // On a computer nothing is blocked.
        assertTrue(formChoices(canEdit = true, googleSupported = true, hookAvailable = null).all { it.blocked == null })
    }

    @Test
    fun theReceptionLinkIsAbsentUntilItExists() {
        val choices = formChoices(canEdit = true, googleSupported = true, hookAvailable = null)
        assertEquals(listOf(FormChoice.GOOGLE_FORMS, FormChoice.GOOGLE_SHEETS, FormChoice.CSV), choices.map { it.choice })
    }

    @Test
    fun theReceptionLinkNeedsTheServer() {
        val choices = formChoices(canEdit = true, googleSupported = true, hookAvailable = false)
        assertEquals(4, choices.size)
        assertEquals(FormChoiceState(FormChoice.WEBHOOK, ChoiceBlock.NEEDS_SERVER), choices[2])
        assertEquals(FormChoice.CSV, choices[3].choice)
        assertNull(formChoices(canEdit = true, googleSupported = true, hookAvailable = true)[2].blocked)
    }

    // Champs

    private fun field(id: String, sourceKey: String, label: String = "Champ") =
        OnboardingField(id, label, OnboardingTarget.CUSTOM, primary = false, active = true, sourceKey = sourceKey)

    @Test
    fun aFieldShowsItsQuestion() {
        assertEquals("Ton prénom", questionOf(field("f1", "1111aaaa"), formSource))
        // Spaces around a stored key do not hide the question.
        assertEquals("Quel poste ?", questionOf(field("f2", " 2222bbbb "), formSource))
        // A question the stored form no longer lists (the form changed since): the field's own label.
        assertEquals("Ancien", questionOf(field("f3", "9999zzzz", label = "Ancien"), formSource))
        assertEquals("Ancien", questionOf(field("f3", "9999zzzz", label = "Ancien"), null))
    }

    @Test
    fun aFieldShowsItsQuestionOnlyWhenItSaysMoreThanItsName() {
        assertEquals(FieldOrigin.Manual, fieldOrigin(field("f1", ""), formSource))
        // Imported fields are named after their question: nothing more to show.
        assertEquals(FieldOrigin.SameAsName, fieldOrigin(field("f1", "1111aaaa", label = "Ton prénom"), formSource))
        assertEquals(FieldOrigin.SameAsName, fieldOrigin(field("f2", "2222bbbb", label = "Quel poste ?"), formSource))
        assertEquals(FieldOrigin.Question("Ton prénom"), fieldOrigin(field("f1", "1111aaaa", label = "Prénom"), formSource))
        // A question the form no longer lists reads as the field's own name.
        assertEquals(FieldOrigin.SameAsName, fieldOrigin(field("f3", "9999zzzz", label = "Ancien"), formSource))
    }

    @Test
    fun aManualFieldShowsNone() {
        assertNull(questionOf(field("f1", ""), formSource))
        assertNull(questionOf(field("f1", "  "), formSource))
        assertNull(questionOf(field("f1", ""), null))
    }

    // Addresses

    @Test
    fun anAddressIsReadForTheKindChosen() {
        assertEquals(
            LinkTarget.Form(formId),
            linkTarget(OnboardingSourceKind.GOOGLE_FORMS, "https://docs.google.com/forms/d/$formId/edit"),
        )
        assertEquals(
            LinkTarget.Sheet(SheetRef(sheetId, 12)),
            linkTarget(OnboardingSourceKind.GOOGLE_SHEETS, "https://docs.google.com/spreadsheets/d/$sheetId/edit#gid=12"),
        )
        assertEquals(LinkTarget.Refused("BAD_ADDRESS"), linkTarget(OnboardingSourceKind.GOOGLE_FORMS, "https://example.org"))
        assertEquals(LinkTarget.Refused("BAD_ADDRESS"), linkTarget(OnboardingSourceKind.GOOGLE_SHEETS, "  "))
        assertEquals(LinkTarget.Refused("BAD_ADDRESS"), linkTarget(OnboardingSourceKind.CSV, formId))
    }

    @Test
    fun anAnsweringLinkAsksForTheEditingPage() {
        for (address in listOf(
            "https://docs.google.com/forms/d/e/1FAIpQLSc0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJ/viewform",
            "https://forms.gle/AbCdEf123",
            "1FAIpQLSc0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJ",
        )) {
            assertEquals(LinkTarget.Refused("PUBLISHED_LINK"), linkTarget(OnboardingSourceKind.GOOGLE_FORMS, address), address)
        }
    }

    @Test
    fun anAddressOfTheOtherKindSaysSo() {
        assertEquals(
            LinkTarget.Refused("IS_SHEET"),
            linkTarget(OnboardingSourceKind.GOOGLE_FORMS, "https://docs.google.com/spreadsheets/d/$sheetId/edit#gid=0"),
        )
        assertEquals(
            LinkTarget.Refused("IS_FORM"),
            linkTarget(OnboardingSourceKind.GOOGLE_SHEETS, "https://docs.google.com/forms/d/$formId/edit"),
        )
        assertEquals(LinkTarget.Refused("IS_FORM"), linkTarget(OnboardingSourceKind.GOOGLE_SHEETS, "https://forms.gle/AbCdEf123"))
    }

    @Test
    fun everyCodeHasItsSentence() {
        val forms = OnboardingSourceKind.GOOGLE_FORMS
        val sheets = OnboardingSourceKind.GOOGLE_SHEETS
        val csv = OnboardingSourceKind.CSV
        assertEquals(LinkProblem.ADDRESS, linkProblem("BAD_ADDRESS", forms))
        assertEquals(LinkProblem.PUBLISHED, linkProblem("PUBLISHED_LINK", forms))
        assertEquals(LinkProblem.IS_SHEET, linkProblem("IS_SHEET", forms))
        assertEquals(LinkProblem.IS_FORM, linkProblem("IS_FORM", sheets))
        assertEquals(LinkProblem.CONSENT_REFUSED, linkProblem("CONSENT_REFUSED", forms))
        assertEquals(LinkProblem.CONSENT_REFUSED, linkProblem("NO_CONSENT", sheets))
        assertEquals(LinkProblem.NOT_SAVED, linkProblem("NOT_SAVED", forms))
        assertEquals(LinkProblem.CSV_NOT_SAVED, linkProblem("NOT_SAVED", csv))
        assertEquals(LinkProblem.NOT_ADMIN, linkProblem("NOT_ADMIN", csv))
        assertEquals(LinkProblem.NO_TAB, linkProblem("NO_TAB", sheets))
        assertEquals(LinkProblem.NOT_FOUND, linkProblem("NOT_FOUND", forms))
        assertEquals(LinkProblem.NO_ACCESS, linkProblem("NO_ACCESS", sheets))
        assertEquals(LinkProblem.API_DISABLED, linkProblem("API_DISABLED", forms))
        assertEquals(LinkProblem.FORM_TOO_BIG, linkProblem("TOO_BIG", forms))
        assertEquals(LinkProblem.SHEET_TOO_BIG, linkProblem("TOO_BIG", sheets))
        assertEquals(LinkProblem.CSV_TOO_BIG, linkProblem("TOO_BIG", csv))
        assertEquals(LinkProblem.SHEET_SHAPE, linkProblem("BAD_SHAPE", sheets))
        assertEquals(LinkProblem.OTHER, linkProblem("BAD_SHAPE", forms))
        for (code in listOf("NETWORK", "HTTP_429", "HTTP_503")) assertEquals(LinkProblem.RETRY, linkProblem(code, forms), code)
        assertEquals(LinkProblem.CSV_UNREADABLE, linkProblem("UNREADABLE", csv))
        assertEquals(LinkProblem.CSV_EMPTY, linkProblem("EMPTY", csv))
        assertEquals(LinkProblem.CSV_HEADER_ONLY, linkProblem("HEADER_ONLY", csv))
        assertEquals(LinkProblem.OTHER, linkProblem("HTTP_302", forms))
    }

    // Linking

    private fun FakeGateway.seed(source: OnboardingFormSource? = null) {
        docs["$CONFIG/${OnboardingPaths.BOARD}"] = boardToMap(defaultBoard(names), 1L)
        docs["$CONFIG/${OnboardingPaths.FIELDS}"] = fieldsToMap(defaultFields(names), 1L)
        if (source != null) docs[SOURCE_KEY] = formSourceToMap(source, 1L)
    }

    private suspend fun service(gateway: FakeGateway, load: Boolean = true): OnboardingService {
        val service = OnboardingService(ORG, gateway, clock = { now }, newId = { "n" }, actor = { "Leo" })
        service.start()
        if (load) {
            gateway.push(PEOPLE)
            gateway.push(CONFIG)
        }
        return service
    }

    private class Consent(var grant: Boolean) {
        val asked = mutableListOf<List<String>>()
        var onGranted: () -> Unit = {}
    }

    private fun linker(
        service: OnboardingService,
        http: OnboardingHttp,
        consent: Consent = Consent(grant = false),
        credential: Boolean = true,
        admin: Boolean = true,
    ) = OnboardingFormLinker(
        service = service,
        sheets = GoogleSheetsReader(http, zone),
        forms = GoogleFormsReader(http) { now },
        credentialReady = { credential },
        askConsent = { scopes ->
            consent.asked += scopes
            if (consent.grant) consent.onGranted()
            consent.grant
        },
        zone = zone,
        isOrgAdmin = { admin },
    )

    private val formUrl = "https://forms.googleapis.com/v1/forms/$formId?prettyPrint=false" +
        "&fields=formId%2Cinfo%28title%2CdocumentTitle%29%2Citems%28itemId%2Ctitle%2CquestionItem%2CquestionGroupItem%29"
    private val responsesUrl = "https://forms.googleapis.com/v1/forms/$formId/responses?pageSize=1000&prettyPrint=false" +
        "&fields=responses%28responseId%2CcreateTime%2ClastSubmittedTime%2Canswers%29%2CnextPageToken"

    private val form = """
        {"formId":"$formId","info":{"title":"Bénévoles 2027"},
         "items":[
           {"itemId":"a1","title":"Prénom","questionItem":{"question":{"questionId":"1111aaaa","textQuestion":{}}}},
           {"itemId":"a2","title":"Quel poste ?","questionItem":{"question":{"questionId":"2222bbbb","textQuestion":{}}}}
         ]}
    """.trimIndent()

    private val responses = """
        {"responses":[
          {"responseId":"ACYDBNa","createTime":"2026-12-12T13:45:11Z","lastSubmittedTime":"2026-12-12T13:45:11Z",
           "answers":{"1111aaaa":{"questionId":"1111aaaa","textAnswers":{"answers":[{"value":"Léa"}]}}}},
          {"responseId":"ACYDBNb","createTime":"2026-12-13T09:00:00Z","lastSubmittedTime":"2026-12-13T09:00:00Z",
           "answers":{"1111aaaa":{"questionId":"1111aaaa","textAnswers":{"answers":[{"value":"Noé"}]}}}}
        ]}
    """.trimIndent()

    private fun formsHttp() = FakeOnboardingHttp(
        mutableMapOf(formUrl to HttpReply(200, form), responsesUrl to HttpReply(200, responses)),
    )

    private val missingScope = HttpReply(
        403,
        """{"error":{"code":403,"status":"PERMISSION_DENIED","details":[{"reason":"ACCESS_TOKEN_SCOPE_INSUFFICIENT"}]}}""",
    )

    private fun FakeGateway.cards() = docs.keys.filter { it.startsWith("$PEOPLE/") }

    @Test
    fun aFormIsReadThenLinkedThenImported() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        val outcome = linker(service(gateway), formsHttp()).link(OnboardingSourceKind.GOOGLE_FORMS, "https://docs.google.com/forms/d/$formId/edit")
        val done = assertIs<LinkOutcome.Done>(outcome)
        assertEquals(2, done.result.created)
        assertEquals("Bénévoles 2027", done.title)
        assertEquals(2, done.questions)
        val source = formSourceFromMap(gateway.docs.getValue(SOURCE_KEY))!!
        assertEquals(OnboardingSourceKind.GOOGLE_FORMS, source.kind)
        assertEquals(formId, source.sourceId)
        assertEquals(onboardingSourceKey(source), done.sourceKey)
        assertEquals(2, gateway.cards().size)
        val intake = intakeFromMap(gateway.docs.getValue(INTAKE_KEY))!!
        assertEquals(now, intake.lastCheckAt)
        assertEquals(2, intake.lastCheckCount)
        assertEquals(onboardingSourceKey(source), intake.sourceKey)
    }

    @Test
    fun theWritesAreAnnouncedOnceBeforeTheyStart() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        var announced = 0
        val l = linker(service(gateway), formsHttp())
        assertIs<LinkOutcome.Done>(
            l.link(OnboardingSourceKind.GOOGLE_FORMS, formId) {
                // Nothing is written yet when the dialog turns Cancel off.
                assertTrue(gateway.writes.isEmpty())
                announced++
                true
            },
        )
        assertEquals(1, announced)
        val refused = linker(service(FakeGateway().apply { seed() }), FakeOnboardingHttp())
        assertIs<LinkOutcome.Failed>(refused.link(OnboardingSourceKind.GOOGLE_FORMS, formId) { announced++; true })
        assertEquals(1, announced)
    }

    @Test
    fun aCancelDuringTheSourceWriteStillEndsWithTheFormLinkedAndImported() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        val l = linker(service(gateway), formsHttp())
        val job = launch { l.link(OnboardingSourceKind.GOOGLE_FORMS, formId) }
        gateway.afterWrite = { key -> if (key == SOURCE_KEY) job.cancel() }
        job.join()
        gateway.afterWrite = null

        assertEquals(formId, formSourceFromMap(gateway.docs.getValue(SOURCE_KEY))!!.sourceId)
        assertEquals(onboardingSourceKey(OnboardingSourceKind.GOOGLE_FORMS, formId), intakeFromMap(gateway.docs.getValue(INTAKE_KEY))!!.sourceKey)
        assertEquals(2, gateway.cards().size)
        assertTrue(fieldsFromMap(gateway.docs.getValue(FIELDS_KEY))!!.any { it.sourceKey == "2222bbbb" })
    }

    @Test
    fun aCancelBeforeAnyWriteWritesNothing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        val consent = Consent(grant = true)
        val l = linker(service(gateway), formsHttp(), consent, credential = false)
        lateinit var job: Job
        consent.onGranted = { job.cancel() }
        job = launch { l.link(OnboardingSourceKind.GOOGLE_FORMS, formId) }
        job.join()
        assertTrue(gateway.writes.isEmpty())
        assertFalse(SOURCE_KEY in gateway.docs)

        // The caller lost the race to cancel: the linker stops before its first write.
        assertFailsWith<CancellationException> { l.link(OnboardingSourceKind.GOOGLE_FORMS, formId) { false } }
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun aRefusedRestoreIsReported() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        gateway.deniedPaths += SOURCE_KEY
        // The fields write goes through, then the rules refuse the source and the fields put back.
        gateway.afterWrite = { key -> if (key == FIELDS_KEY) gateway.deniedPaths += FIELDS_KEY }
        val outcome = linker(service(gateway), formsHttp()).link(OnboardingSourceKind.GOOGLE_FORMS, formId)
        assertEquals(LinkOutcome.Failed("FIELDS_UNSURE"), outcome)
        assertEquals(LinkProblem.FIELDS_UNSURE, linkProblem("FIELDS_UNSURE", OnboardingSourceKind.GOOGLE_FORMS))
    }

    @Test
    fun theAdminCheckHoldsOnlyForTheOrganisationWrittenTo() {
        assertTrue(adminCheckHolds(isAdmin = true, checkedOrgBefore = "a", checkedOrgAfter = "a", serviceOrg = "a", serviceCurrent = true))
        assertFalse(adminCheckHolds(isAdmin = false, checkedOrgBefore = "a", checkedOrgAfter = "a", serviceOrg = "a", serviceCurrent = true))
        // The organisation changed while the role was read, or the service belongs to another one.
        assertFalse(adminCheckHolds(isAdmin = true, checkedOrgBefore = "a", checkedOrgAfter = "b", serviceOrg = "a", serviceCurrent = true))
        assertFalse(adminCheckHolds(isAdmin = true, checkedOrgBefore = "b", checkedOrgAfter = "b", serviceOrg = "a", serviceCurrent = true))
        assertFalse(adminCheckHolds(isAdmin = true, checkedOrgBefore = "a", checkedOrgAfter = "a", serviceOrg = "a", serviceCurrent = false))
        assertFalse(adminCheckHolds(isAdmin = true, checkedOrgBefore = "", checkedOrgAfter = "", serviceOrg = "", serviceCurrent = true))
    }

    @Test
    fun anImportThatFailsAfterTheLinkSaysWhatItDid() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        gateway.deniedPaths += "$PEOPLE/${responseDocId(OnboardingSourceKind.GOOGLE_FORMS, formId, "ACYDBNa")}"
        val outcome = assertIs<LinkOutcome.Done>(linker(service(gateway), formsHttp()).link(OnboardingSourceKind.GOOGLE_FORMS, formId))
        assertEquals(1, outcome.result.created)
        assertEquals(1, outcome.result.failed)
        // Linked, but the check is not recorded: the next check reads everything again.
        val intake = intakeFromMap(gateway.docs.getValue(INTAKE_KEY))!!
        assertEquals(0L, intake.lastCheckAt)
        assertEquals("", intake.cursor)
        assertEquals(outcome.sourceKey, intake.sourceKey)
    }

    @Test
    fun onlyTheOrganisationAdminChangesTheForm() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource) }
        val before = gateway.docs.toMap()
        val http = formsHttp()
        val consent = Consent(grant = true)
        val l = linker(service(gateway), http, consent, admin = false)
        assertEquals(LinkOutcome.Failed("NOT_ADMIN"), l.link(OnboardingSourceKind.GOOGLE_FORMS, formId))
        // Columns that all match existing fields would only write cards, which the rules allow to any admin.
        assertEquals(LinkOutcome.Failed("NOT_ADMIN"), l.importCsv(csv("Prénom;Nom\nLéa;Martin\n")))
        assertFalse(l.unlink())
        assertTrue(http.requested.isEmpty())
        assertTrue(consent.asked.isEmpty())
        assertEquals(before, gateway.docs.toMap())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun theOrganisationAdminUnlinks() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource) }
        assertTrue(linker(service(gateway), FakeOnboardingHttp()).unlink())
        assertFalse(SOURCE_KEY in gateway.docs)
    }

    @Test
    fun aSheetIsLinkedUnderTheTabActuallyRead() = runBlocking<Unit> {
        val base = "https://sheets.googleapis.com/v4/spreadsheets/$sheetId"
        val tab = "%27Feuille%201%27"
        val http = FakeOnboardingHttp(
            mutableMapOf(
                "$base?fields=properties(title,timeZone),sheets.properties(sheetId,title)" to HttpReply(
                    200,
                    """{"properties":{"title":"Inscriptions"},"sheets":[{"properties":{"sheetId":77,"title":"Feuille 1"}}]}""",
                ),
                "$base/values/$tab?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE" to HttpReply(
                    200,
                    """{"values":[["Prénom","Nom"],["Zoé","Rey"]]}""",
                ),
                "$base/values/$tab%21A%3AA?majorDimension=ROWS&valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=SERIAL_NUMBER" to
                    HttpReply(200, """{"values":[["Prénom"],["Zoé"]]}"""),
            ),
        )
        val gateway = FakeGateway().apply { seed() }
        // The address names no tab: the first one is read, and its own id is stored.
        val outcome = linker(service(gateway), http).link(OnboardingSourceKind.GOOGLE_SHEETS, "https://docs.google.com/spreadsheets/d/$sheetId/edit")
        assertEquals(1, assertIs<LinkOutcome.Done>(outcome).result.created)
        val source = formSourceFromMap(gateway.docs.getValue(SOURCE_KEY))!!
        assertEquals("$sheetId:77", source.sourceId)
        assertFalse(source.timestamped)
    }

    @Test
    fun aFailedReadLinksNothing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource) }
        val before = gateway.docs.getValue(SOURCE_KEY)
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(403, """{"error":{"code":403,"status":"PERMISSION_DENIED"}}""")))
        val outcome = linker(service(gateway), http).link(OnboardingSourceKind.GOOGLE_FORMS, "https://docs.google.com/forms/d/$formId/edit")
        assertEquals(LinkOutcome.Failed("NO_ACCESS"), outcome)
        assertEquals(before, gateway.docs.getValue(SOURCE_KEY))
        assertTrue(gateway.cards().isEmpty())
        assertFalse(INTAKE_KEY in gateway.docs)
    }

    @Test
    fun anAddressThatCannotBeReadIsNeverAsked() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        val http = formsHttp()
        val consent = Consent(grant = true)
        val l = linker(service(gateway), http, consent)
        assertEquals(LinkOutcome.Failed("PUBLISHED_LINK"), l.link(OnboardingSourceKind.GOOGLE_FORMS, "https://forms.gle/AbCdEf123"))
        assertEquals(LinkOutcome.Failed("IS_SHEET"), l.link(OnboardingSourceKind.GOOGLE_FORMS, "https://docs.google.com/spreadsheets/d/$sheetId/edit"))
        assertTrue(http.requested.isEmpty())
        assertTrue(consent.asked.isEmpty())
        assertFalse(SOURCE_KEY in gateway.docs)
    }

    @Test
    fun consentIsAskedOnlyWhenGoogleSaysItIsMissing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        val granted = formsHttp()
        var consentGiven = false
        val http = OnboardingHttp { url -> if (consentGiven) granted.get(url) else missingScope }
        val consent = Consent(grant = true).apply { onGranted = { consentGiven = true } }
        val outcome = linker(service(gateway), http, consent).link(OnboardingSourceKind.GOOGLE_FORMS, formId)
        val done = assertIs<LinkOutcome.Done>(outcome)
        assertTrue(done.consentGiven)
        assertEquals(listOf(scopesFor(OnboardingSourceKind.GOOGLE_FORMS)), consent.asked)
        assertEquals(2, gateway.cards().size)

        // Readable without asking: no consent screen.
        val gateway2 = FakeGateway().apply { seed() }
        val consent2 = Consent(grant = true)
        val outcome2 = linker(service(gateway2), formsHttp(), consent2).link(OnboardingSourceKind.GOOGLE_FORMS, formId)
        assertFalse(assertIs<LinkOutcome.Done>(outcome2).consentGiven)
        assertTrue(consent2.asked.isEmpty())
    }

    @Test
    fun withoutACredentialConsentComesBeforeAnyRead() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        val http = formsHttp()
        val consent = Consent(grant = false)
        val outcome = linker(service(gateway), http, consent, credential = false).link(OnboardingSourceKind.GOOGLE_FORMS, formId)
        assertEquals(LinkOutcome.Failed("CONSENT_REFUSED"), outcome)
        assertEquals(1, consent.asked.size)
        assertTrue(http.requested.isEmpty())
    }

    @Test
    fun aRefusedConsentLeavesEverythingAsItWas() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource) }
        val before = gateway.docs.toMap()
        val consent = Consent(grant = false)
        val outcome = linker(service(gateway), OnboardingHttp { missingScope }, consent).link(OnboardingSourceKind.GOOGLE_FORMS, formId)
        assertEquals(LinkOutcome.Failed("CONSENT_REFUSED"), outcome)
        assertEquals(before, gateway.docs.toMap())
    }

    @Test
    fun consentThatStillDoesNotReadIsRefused() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        // The consent screen answered, but a scope was left unticked.
        val outcome = linker(service(gateway), OnboardingHttp { missingScope }, Consent(grant = true)).link(OnboardingSourceKind.GOOGLE_FORMS, formId)
        assertEquals(LinkOutcome.Failed("CONSENT_REFUSED"), outcome)
        assertFalse(SOURCE_KEY in gateway.docs)
    }

    @Test
    fun nothingIsLinkedBeforeTheBoardIsLoaded() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        val http = formsHttp()
        val outcome = linker(service(gateway, load = false), http).link(OnboardingSourceKind.GOOGLE_FORMS, formId)
        assertEquals(LinkOutcome.Failed("NOT_SAVED"), outcome)
        assertTrue(http.requested.isEmpty())
    }

    @Test
    fun aRefusedSourceWriteIsNotSaved() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        gateway.deniedPaths += SOURCE_KEY
        val outcome = linker(service(gateway), formsHttp()).link(OnboardingSourceKind.GOOGLE_FORMS, formId)
        assertEquals(LinkOutcome.Failed("NOT_SAVED"), outcome)
        assertTrue(gateway.cards().isEmpty())
    }

    // CSV

    private fun csv(text: String) = text.toByteArray(Charsets.UTF_8)

    @Test
    fun aCsvIsImportedOnceAndLeavesTheLinkedFormAlone() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource) }
        val before = gateway.docs.getValue(SOURCE_KEY)
        val l = linker(service(gateway), FakeOnboardingHttp())
        val file = csv("Prénom;Nom;Taille\nLéa;Martin;M\nNoé;Favre;L\n")
        val first = assertIs<LinkOutcome.Done>(l.importCsv(file))
        assertEquals(ImportResult(2, 0, 0, 0), first.result)
        assertEquals(0, first.droppedColumns)
        val again = assertIs<LinkOutcome.Done>(l.importCsv(file))
        assertEquals(0, again.result.created)
        assertEquals(2, again.result.skipped)
        assertEquals(before, gateway.docs.getValue(SOURCE_KEY))
        assertFalse(INTAKE_KEY in gateway.docs)
    }

    @Test
    fun aCsvThatCannotBeUsedSaysWhy() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        val l = linker(service(gateway), FakeOnboardingHttp())
        assertEquals(LinkOutcome.Failed("EMPTY"), l.importCsv(ByteArray(0)))
        assertEquals(LinkOutcome.Failed("HEADER_ONLY"), l.importCsv(csv("Prénom;Nom\n")))
        assertEquals(LinkOutcome.Failed("TOO_BIG"), l.importCsv(ByteArray(CSV_MAX_BYTES + 1) { 'a'.code.toByte() }))
        assertEquals(LinkOutcome.Failed("UNREADABLE"), l.importCsv(csv("Prénom;Nom\n\"Léa;Martin\n")))
        assertTrue(gateway.cards().isEmpty())
        assertEquals(LinkOutcome.Failed("NOT_SAVED"), linker(service(FakeGateway().apply { seed() }, load = false), FakeOnboardingHttp()).importCsv(csv("A;B\n1;2\n")))
    }

    @Test
    fun columnsPastTheFieldLimitAreCounted() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed() }
        val header = (1..62).joinToString(";") { "Colonne $it" }
        val row = (1..62).joinToString(";") { "v$it" }
        val outcome = assertIs<LinkOutcome.Done>(linker(service(gateway), FakeOnboardingHttp()).importCsv(csv("$header\n$row\n")))
        // 2 columns past the 60 questions of a table, and 4 more that found no room among the 60 fields
        // (the 4 default fields stay and are not theirs).
        assertEquals(6, outcome.droppedColumns)
        assertEquals(1, outcome.result.created)
    }

    // The reception link and the server (Task 12)

    private fun serverNote(
        runAt: Long = now - 60_000L,
        hook: Boolean? = true,
        checkCode: String = "",
        checkKey: String = "",
        checkAt: Long = 0L,
    ) = OnboardingServerInfo(runAt, "srv@p.iam.gserviceaccount.com", hook, checkCode, checkKey, checkAt)

    @Test
    fun aTokenIsThirtyTwoLettersAndDigits() {
        val one = newHookToken()
        val two = newHookToken()
        assertTrue(Regex("^[A-Za-z0-9]{32}$").matches(one), one.length.toString())
        assertTrue(Regex("^[A-Za-z0-9]{32}$").matches(two))
        assertTrue(one != two)
        assertTrue(isHookToken(one))
        assertFalse(isHookToken(one.dropLast(1)))
        assertFalse(isHookToken(one.dropLast(1) + "-"))
        // Every one of the 62 characters can come out, none other.
        val seen = HashSet<Char>()
        repeat(400) { seen.addAll(newHookToken().toList()) }
        assertEquals(62, seen.size)
    }

    @Test
    fun theAddressIsSiteOrgToken() {
        val token = "A".repeat(32)
        assertEquals("https://x.web.app/h/org1/$token", hookAddress("https://x.web.app/", "org1", token))
        assertEquals("https://x.web.app/h/org1/$token", hookAddress(" https://x.web.app ", "org1", token))
    }

    @Test
    fun theLinkNeedsALiveServerAndASite() {
        val site = "https://x.web.app"
        assertTrue(hookAvailable(serverNote(), site, now))
        assertFalse(hookAvailable(serverNote(runAt = now - 46 * 60_000L), site, now))
        assertFalse(hookAvailable(serverNote(), " ", now))
        assertFalse(hookAvailable(serverNote(hook = false), site, now))
        assertFalse(hookAvailable(serverNote(hook = null), site, now))
        assertFalse(hookAvailable(null, site, now))
    }

    @Test
    fun theHookStateSaysWhyTheLinkIsMissing() {
        val site = "https://x.web.app"
        assertEquals(HookState.AVAILABLE, hookState(serverNote(), site, now))
        assertEquals(HookState.NO_SERVER, hookState(null, site, now))
        assertEquals(HookState.NO_SERVER, hookState(serverNote(), "", now))
        assertEquals(HookState.NO_SERVER, hookState(serverNote(runAt = 0L), site, now))
        assertEquals(HookState.SERVER_SILENT, hookState(serverNote(runAt = now - 46 * 60_000L), site, now))
        assertEquals(HookState.REFUSED, hookState(serverNote(hook = false), site, now))
        assertEquals(HookState.UNKNOWN, hookState(serverNote(hook = null), site, now))
        // The choice in the block follows it.
        assertEquals(ChoiceBlock.NEEDS_SERVER, formChoices(true, true, hookAvailable(serverNote(hook = false), site, now))[2].blocked)
    }

    @Test
    fun theServerCodeIsShownOnlyForTheFormLinkedNow() {
        val key = "GOOGLE_FORMS|$formId"
        assertTrue(serverCheckCodeApplies(serverNote(checkCode = "NO_ACCESS", checkKey = key), key))
        assertFalse(serverCheckCodeApplies(serverNote(checkCode = "NO_ACCESS", checkKey = "GOOGLE_FORMS|other"), key))
        assertFalse(serverCheckCodeApplies(serverNote(checkCode = "", checkKey = key), key))
        assertFalse(serverCheckCodeApplies(serverNote(checkCode = "NO_ACCESS", checkKey = ""), key))
        assertFalse(serverCheckCodeApplies(serverNote(checkCode = "NO_ACCESS", checkKey = ""), ""))
        assertFalse(serverCheckCodeApplies(null, key))
    }

    @Test
    fun theServerReadingHasOneStatePerCase() {
        val source = OnboardingFormSource(OnboardingSourceKind.GOOGLE_SHEETS, "$sheetId:0", "Inscriptions", emptyList())
        val key = onboardingSourceKey(source)
        assertEquals(ServerRead.NotYet, serverRead(serverNote(), source, alive = true))
        assertEquals(ServerRead.NotYet, serverRead(serverNote(checkKey = "GOOGLE_FORMS|x", checkAt = now), source, alive = true))
        assertEquals(ServerRead.Reads, serverRead(serverNote(checkKey = key, checkAt = now), source, alive = true))
        assertEquals(ServerRead.Problem(ServerProblem.NO_ACCESS, "NO_ACCESS"), serverRead(serverNote(checkCode = "NO_ACCESS", checkKey = key), source, alive = true))
        assertEquals(ServerRead.Problem(ServerProblem.NO_ACCESS, "NOT_FOUND"), serverRead(serverNote(checkCode = "NOT_FOUND", checkKey = key), source, alive = true))
        assertEquals(ServerRead.Problem(ServerProblem.API_DISABLED, "API_DISABLED"), serverRead(serverNote(checkCode = "API_DISABLED", checkKey = key), source, alive = true))
        assertEquals(ServerRead.Problem(ServerProblem.NO_TOKEN, "NO_CONSENT"), serverRead(serverNote(checkCode = "NO_CONSENT", checkKey = key), source, alive = true))
        assertEquals(ServerRead.Problem(ServerProblem.NO_TOKEN, "TOKEN_SIGN_403"), serverRead(serverNote(checkCode = "TOKEN_SIGN_403", checkKey = key), source, alive = true))
        assertEquals(ServerRead.Problem(ServerProblem.OTHER, "WEIRD"), serverRead(serverNote(checkCode = "WEIRD", checkKey = key), source, alive = true))
        // A code that is not a plain code is shown cleaned, never as written.
        assertEquals(ServerRead.Problem(ServerProblem.OTHER, "X"), serverRead(serverNote(checkCode = "X: léa@x", checkKey = key), source, alive = true))
        assertEquals(ServerRead.NotYet, serverRead(null, source, alive = true))
        // A silent server promises nothing, whatever its last note said.
        assertEquals(ServerRead.Silent, serverRead(serverNote(checkKey = key, checkAt = now), source, alive = false))
        assertEquals(ServerRead.Silent, serverRead(serverNote(checkCode = "NO_ACCESS", checkKey = key), source, alive = false))
    }

    @Test
    fun theLinkedFormIsConnectedOnlyWhenNothingSaysOtherwise() {
        val form = OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "f", "T", emptyList())
        val hook = OnboardingFormSource(OnboardingSourceKind.WEBHOOK, "hook", "", emptyList())
        assertEquals(LinkedPill.CONNECTED, linkedPill(form, CheckStatus.Done(1L, 0)))
        assertEquals(LinkedPill.CONNECTED, linkedPill(form, CheckStatus.Never))
        assertEquals(LinkedPill.FAILED, linkedPill(form, CheckStatus.Failed("NO_TAB")))
        assertEquals(LinkedPill.WAITING, linkedPill(hook, CheckStatus.WaitingForFirstAnswer))
        assertEquals(LinkedPill.WAITING, linkedPill(hook, CheckStatus.Never))
        assertEquals(LinkedPill.CONNECTED, linkedPill(hook, CheckStatus.Done(1L, 1)))
        assertEquals(LinkedPill.FAILED, linkedPill(hook, CheckStatus.Failed("BAD_BODY")))
        // A reception link the site no longer reaches is in error, whatever it received before.
        assertEquals(LinkedPill.FAILED, linkedPill(hook, CheckStatus.Done(1L, 1), HookState.REFUSED))
        assertEquals(LinkedPill.FAILED, linkedPill(hook, CheckStatus.WaitingForFirstAnswer, HookState.REFUSED))
        assertEquals(LinkedPill.CONNECTED, linkedPill(hook, CheckStatus.Done(1L, 1), HookState.UNKNOWN))
        // A Google form does not go through the site.
        assertEquals(LinkedPill.CONNECTED, linkedPill(form, CheckStatus.Done(1L, 0), HookState.REFUSED))
    }

    @Test
    fun addressesMayBreakAfterTheirSeparatorsOnScreenOnly() {
        val zw = "\u200B"
        assertEquals("https:/$zw/$zw" + "asso.$zw" + "web.$zw" + "app/${zw}h/${zw}org/${zw}Tok3n", displayBreaks("https://asso.web.app/h/org/Tok3n"))
        assertEquals("check@${zw}asso-1.${zw}iam.${zw}gserviceaccount.${zw}com", displayBreaks("check@asso-1.iam.gserviceaccount.com"))
        // Nothing after a final separator, nothing added to a word.
        assertEquals("a/", displayBreaks("a/"))
        assertEquals("Ville", displayBreaks("Ville"))
        // What is shown, without the break points, is the value itself.
        val shown = displayBreaks("https://asso.web.app/h/org/Tok3n")
        assertEquals("https://asso.web.app/h/org/Tok3n", shown.replace(zw, ""))
    }

    @Test
    fun theSwitchLineSaysWhatTheServerCanDo() {
        val alive = serverNote(runAt = now - 60_000L)
        val silent = serverNote(runAt = now - 46 * 60_000L)
        assertEquals(ServerSwitchLine.HINT, serverSwitchLine(alive, now, checked = false))
        assertEquals(ServerSwitchLine.HINT, serverSwitchLine(alive, now, checked = true))
        assertEquals(ServerSwitchLine.NEEDS_SERVER, serverSwitchLine(null, now, checked = false))
        assertEquals(ServerSwitchLine.NEEDS_SERVER, serverSwitchLine(serverNote(runAt = 0L), now, checked = true))
        assertEquals(ServerSwitchLine.SILENT, serverSwitchLine(silent, now, checked = false))
        // Checked: the line under the switch says it, in the error colour; the subtitle does not repeat it.
        assertEquals(ServerSwitchLine.HINT, serverSwitchLine(silent, now, checked = true))
    }


    @Test
    fun onlyReceivedFieldsWithoutAnyAnswerAreOffered() {
        val junk = OnboardingField(questionFieldId("spam"), "spam", OnboardingTarget.CUSTOM, false, true, "spam")
        val answered = OnboardingField(questionFieldId("ville"), "Ville", OnboardingTarget.CUSTOM, false, true, "ville")
        val adopted = defaultFields(names).first().copy(sourceKey = "question_a")
        val manual = OnboardingField("f_abc", "Taille", OnboardingTarget.CUSTOM, false, true, "")
        // A field that only carries a q_ id of another key is not one of these.
        val renamed = OnboardingField(questionFieldId("x"), "x", OnboardingTarget.CUSTOM, false, true, "y")
        val fields = listOf(adopted, junk, answered, manual, renamed)
        val card = OnboardingPerson(
            id = "r_1", status = OnboardingStatus.ARCHIVED, columnId = "c_new", order = 0.0, seen = true, createdAt = 1L,
            archivedAt = 2L, lastModified = 2L, source = OnboardingSource(OnboardingSourceKind.WEBHOOK, "x", 1L),
            fields = mapOf(answered.id to "Bulle", junk.id to " "), edited = emptySet(), checks = emptyMap(), note = "",
        )
        assertEquals(listOf(junk), unusedReceivedFields(fields, listOf(card)))
        assertEquals(listOf(junk, answered), unusedReceivedFields(fields, emptyList()))
    }

    @Test
    fun newQuestionsAreAddedAfterTheOthersAndNeverRelabelled() {
        val current = listOf(OnboardingQuestion("a", "A"), OnboardingQuestion("b", "B"))
        assertNull(questionsWithNew(current, listOf(OnboardingQuestion("b", "B renamed"), OnboardingQuestion(" a ", "A"))))
        assertEquals(
            current + OnboardingQuestion("c", "C"),
            questionsWithNew(current, listOf(OnboardingQuestion("c", "C"), OnboardingQuestion("a", "Z"), OnboardingQuestion("c", "C2"))),
        )
        val full = (1..60).map { OnboardingQuestion("k$it", "Q$it") }
        assertNull(questionsWithNew(full, listOf(OnboardingQuestion("k61", "Q61"))))
    }
}
