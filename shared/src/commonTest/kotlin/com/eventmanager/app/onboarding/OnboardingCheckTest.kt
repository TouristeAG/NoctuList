package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.InstitutionGoogleWebOAuth
import com.eventmanager.app.onboarding.google.FORMS_CURSOR_MARGIN_MS
import com.eventmanager.app.onboarding.google.GoogleFormsReader
import com.eventmanager.app.onboarding.google.GoogleSheetsReader
import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.googleErrorCode
import com.eventmanager.app.onboarding.google.replyForFailure
import com.eventmanager.app.portal.FakeGateway
import kotlinx.coroutines.runBlocking
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val ORG = "org-a"
private const val PEOPLE = OnboardingPaths.PEOPLE
private const val CONFIG = OnboardingPaths.CONFIG
private const val SOURCE_KEY = "$CONFIG/${OnboardingPaths.SOURCE}"
private const val INTAKE_KEY = "$CONFIG/${OnboardingPaths.INTAKE}"

/** Same simple name as the OAuth client's refusal of a refresh, which [replyForFailure] recognises. */
private class TokenResponseException : java.io.IOException("refused")

/** Service on [FakeGateway], readers on [FakeOnboardingHttp]: nothing reaches Google or Firestore. */
class OnboardingCheckTest {
    private val forms = OnboardingSourceKind.GOOGLE_FORMS
    private val sheets = OnboardingSourceKind.GOOGLE_SHEETS
    private val formId = "1AbCdEfGhIjKlMnOpQrStUvWxYz_0123456789-ab"
    private val otherFormId = "1ZyXwVuTsRqPoNmLkJiHgFeDcBa_9876543210-zz"
    private val sheetId = "1SheetSheetSheetSheetSheet_0123456789-cd"
    private val now = 1_797_084_000_000L
    private val cursor = now - 3_600_000L
    private val formKey = onboardingSourceKey(OnboardingSourceKind.GOOGLE_FORMS, formId)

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
        listOf(OnboardingQuestion("1111aaaa", "Prénom")),
    )
    private val hookSource = OnboardingFormSource(OnboardingSourceKind.WEBHOOK, "hook", "", emptyList())
    private val sheetSource = OnboardingFormSource(OnboardingSourceKind.GOOGLE_SHEETS, "$sheetId:123", "Inscriptions", emptyList())

    // Google answers

    private val formUrl = "https://forms.googleapis.com/v1/forms/$formId?prettyPrint=false" +
        "&fields=formId%2Cinfo%28title%2CdocumentTitle%29%2Citems%28itemId%2Ctitle%2CquestionItem%2CquestionGroupItem%29"
    private val allResponsesUrl = "https://forms.googleapis.com/v1/forms/$formId/responses?pageSize=1000&prettyPrint=false" +
        "&fields=responses%28responseId%2CcreateTime%2ClastSubmittedTime%2Canswers%29%2CnextPageToken"

    private fun responsesUrlFrom(cursorMs: Long): String {
        val time = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)
            .format(Instant.ofEpochMilli(cursorMs - FORMS_CURSOR_MARGIN_MS))
        return "$allResponsesUrl&filter=" + URLEncoder.encode("timestamp >= $time", "UTF-8").replace("+", "%20")
    }

    private val form = """
        {"formId":"$formId","info":{"title":"Bénévoles"},
         "items":[{"itemId":"a1","title":"Prénom","questionItem":{"question":{"questionId":"1111aaaa","textQuestion":{}}}}]}
    """.trimIndent()

    private val leaAt = "2026-12-12T13:45:11Z"
    private val leaAtMs = Instant.parse(leaAt).toEpochMilli()

    private val responses = """
        {"responses":[{"responseId":"ACYDBNa","createTime":"$leaAt","lastSubmittedTime":"$leaAt",
          "answers":{"1111aaaa":{"questionId":"1111aaaa","textAnswers":{"answers":[{"value":"Léa"}]}}}}]}
    """.trimIndent()

    private fun formsHttp(responsesUrl: String = responsesUrlFrom(cursor)) = FakeOnboardingHttp(
        mutableMapOf(formUrl to HttpReply(200, form), responsesUrl to HttpReply(200, responses)),
    )

    // Board

    private fun FakeGateway.seed(source: OnboardingFormSource?, intake: OnboardingIntake?) {
        docs["$CONFIG/${OnboardingPaths.BOARD}"] = boardToMap(defaultBoard(names), 1L)
        docs["$CONFIG/${OnboardingPaths.FIELDS}"] = fieldsToMap(defaultFields(names), 1L)
        if (source != null) docs[SOURCE_KEY] = formSourceToMap(source, 1L)
        if (intake != null) docs[INTAKE_KEY] = intakeToMap(intake, 1L)
    }

    private suspend fun started(gateway: FakeGateway): OnboardingService {
        val service = OnboardingService(ORG, gateway, clock = { now }, newId = { "n" }, actor = { "Leo" })
        service.start()
        gateway.push(PEOPLE)
        gateway.push(CONFIG)
        return service
    }

    private fun checker(service: OnboardingService, http: FakeOnboardingHttp) = OnboardingChecker(
        service,
        GoogleSheetsReader(http, ZoneId.of("Europe/Zurich")),
        GoogleFormsReader(http) { now },
    )

    private fun FakeGateway.intake(): OnboardingIntake = intakeFromMap(docs.getValue(INTAKE_KEY))!!

    private fun FakeGateway.cards() = docs.keys.filter { it.startsWith("$PEOPLE/") }

    private val linkedIntake = OnboardingIntake(cursor = cursor.toString(), lastCheckAt = 5L, sourceKey = formKey)

    // Who can check

    @Test
    fun aReceptionLinkIsNeverCheckedByADevice() = runBlocking<Unit> {
        assertEquals(CheckAbility.SERVER_ONLY, checkAbility(hookSource, googleSupported = true, consentRefused = false))
        assertEquals(CheckAbility.SERVER_ONLY, checkAbility(hookSource, googleSupported = false, consentRefused = true))
        val gateway = FakeGateway().apply { seed(hookSource, null) }
        val http = FakeOnboardingHttp()
        val outcome = checker(started(gateway), http).check()
        assertEquals(CheckOutcome.NothingToRead, outcome)
        assertTrue(http.requested.isEmpty())
        assertFalse(INTAKE_KEY in gateway.docs)
    }

    @Test
    fun aDeviceWithoutGoogleCannotCheck() {
        assertEquals(CheckAbility.NO_GOOGLE_HERE, checkAbility(formSource, googleSupported = false, consentRefused = false))
        assertEquals(CheckAbility.NO_GOOGLE_HERE, checkAbility(sheetSource, googleSupported = false, consentRefused = true))
        assertEquals(CheckAbility.NO_SOURCE, checkAbility(null, googleSupported = true, consentRefused = false))
    }

    /** The stored grant is never trusted: only Google refusing a read on this device asks for consent. */
    @Test
    fun consentIsNeededOnlyAfterGoogleRefusedForMissingConsent() {
        assertEquals(CheckAbility.CAN_CHECK, checkAbility(formSource, googleSupported = true, consentRefused = false))
        assertEquals(CheckAbility.CAN_CHECK, checkAbility(sheetSource, googleSupported = true, consentRefused = false))
        assertEquals(CheckAbility.CONSENT_NEEDED, checkAbility(formSource, googleSupported = true, consentRefused = true))
        assertEquals(CheckAbility.CONSENT_NEEDED, checkAbility(sheetSource, googleSupported = true, consentRefused = true))
    }

    @Test
    fun formsNeedBothFormsScopesAndSheetsTheSheetsScope() {
        assertEquals(
            listOf(InstitutionGoogleWebOAuth.SCOPE_FORMS_BODY_READONLY, InstitutionGoogleWebOAuth.SCOPE_FORMS_RESPONSES_READONLY),
            scopesFor(OnboardingSourceKind.GOOGLE_FORMS),
        )
        assertEquals(listOf(InstitutionGoogleWebOAuth.SCOPE_SHEETS_READONLY), scopesFor(OnboardingSourceKind.GOOGLE_SHEETS))
        assertEquals(emptyList(), scopesFor(OnboardingSourceKind.WEBHOOK))
        assertEquals(emptyList(), scopesFor(OnboardingSourceKind.CSV))
        assertEquals(emptyList(), scopesFor(OnboardingSourceKind.MANUAL))
    }

    @Test
    fun theAutomaticCheckWaitsTwoMinutes() {
        assertFalse(shouldAutoCheck(now - 119_999, now))
        assertFalse(shouldAutoCheck(now - 120_000, now))
        assertTrue(shouldAutoCheck(now - 120_001, now))
        assertTrue(shouldAutoCheck(0, now))
        // A check stamped a little in the future (clocks differ slightly) counts as recent.
        assertFalse(shouldAutoCheck(now + 60_000, now))
        assertFalse(shouldAutoCheck(now + 120_000, now))
        // Further ahead (another device's clock is wrong), it does not hold the automatic check back.
        assertTrue(shouldAutoCheck(now + 120_001, now))
    }

    // What a check does

    @Test
    fun aCheckImportsAndMovesTheCursor() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val http = formsHttp()
        val outcome = checker(started(gateway), http).check()

        val result = assertIs<CheckOutcome.Imported>(outcome).result
        assertEquals(1, result.created)
        assertEquals(listOf(formUrl, responsesUrlFrom(cursor)), http.requested)
        assertEquals(1, gateway.cards().size)
        val intake = gateway.intake()
        assertEquals(leaAtMs.toString(), intake.cursor)
        assertEquals(formKey, intake.sourceKey)
        assertEquals(now, intake.lastCheckAt)
        assertEquals(1, intake.lastCheckCount)
        assertEquals("", intake.lastErrorCode)
    }

    @Test
    fun aSecondCheckCreatesNothing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val http = formsHttp()
        val service = started(gateway)
        checker(service, http).check()
        gateway.push(PEOPLE)
        gateway.push(CONFIG)
        // The cursor moved to Léa's time: the second read asks from there, and Google still returns her.
        http.replies[responsesUrlFrom(leaAtMs)] = HttpReply(200, responses)

        val second = assertIs<CheckOutcome.Imported>(checker(service, http).check()).result
        assertEquals(0, second.created)
        assertEquals(1, gateway.cards().size)
        assertEquals(0, gateway.intake().lastCheckCount)
    }

    @Test
    fun aFailedReadIsRecordedAndCreatesNothing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(404, """{"error":{"status":"NOT_FOUND"}}""")))
        val outcome = checker(started(gateway), http).check()

        assertEquals(CheckOutcome.Failed("NOT_FOUND"), outcome)
        val intake = gateway.intake()
        assertEquals("NOT_FOUND", intake.lastErrorCode)
        assertEquals(cursor.toString(), intake.cursor)
        assertEquals(now, intake.lastCheckAt)
        assertTrue(gateway.cards().isEmpty())
    }

    /**
     * No access depends on the Google account of the computer that checks: another admin's account must not make
     * every device say the form is out of reach. It is this device's line only, and nothing is stored.
     */
    @Test
    fun noAccessBelongsToThisComputerAndIsNotStored() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(403, """{"error":{"status":"PERMISSION_DENIED"}}""")))
        val outcome = checker(started(gateway), http).check()

        assertEquals(CheckOutcome.Failed("NO_ACCESS"), outcome)
        assertEquals(linkedIntake, gateway.intake())
        assertTrue(gateway.cards().isEmpty())
    }

    /** Missing consent is this device's matter, not the form's: nothing is stored for the other devices. */
    @Test
    fun aMissingConsentIsNotRecordedAsAFailedCheck() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val http = FakeOnboardingHttp(
            mutableMapOf(formUrl to HttpReply(403, """{"error":{"details":[{"reason":"ACCESS_TOKEN_SCOPE_INSUFFICIENT"}]}}""")),
        )
        val outcome = checker(started(gateway), http).check()

        assertEquals(CheckOutcome.ConsentNeeded, outcome)
        assertEquals(linkedIntake, gateway.intake())
    }

    /** No Google credential on this computer: nothing is read, and no network failure is stored for the others. */
    @Test
    fun withoutAGoogleCredentialNothingIsReadNorStored() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val http = formsHttp()
        val checker = OnboardingChecker(
            started(gateway),
            GoogleSheetsReader(http, ZoneId.of("Europe/Zurich")),
            GoogleFormsReader(http) { now },
            credentialReady = { false },
        )
        assertEquals(CheckOutcome.ConsentNeeded, checker.check())
        assertTrue(http.requested.isEmpty())
        assertEquals(linkedIntake, gateway.intake())
    }

    @Test
    fun aCursorLeftByAnotherFormIsNeverUsed() = runBlocking<Unit> {
        val stale = linkedIntake.copy(sourceKey = onboardingSourceKey(OnboardingSourceKind.GOOGLE_FORMS, otherFormId))
        val gateway = FakeGateway().apply { seed(formSource, stale) }
        val http = formsHttp(responsesUrl = allResponsesUrl)
        assertIs<CheckOutcome.Imported>(checker(started(gateway), http).check())
        assertTrue(http.requested.none { "filter=" in it })
    }

    @Test
    fun aSheetIsReadWholeFromItsTab() = runBlocking<Unit> {
        val base = "https://sheets.googleapis.com/v4/spreadsheets/$sheetId"
        val range = "%27R%C3%A9ponses%27"
        val http = FakeOnboardingHttp(
            mutableMapOf(
                "$base?fields=properties(title,timeZone),sheets.properties(sheetId,title)" to HttpReply(
                    200,
                    """{"properties":{"title":"Inscriptions"},"sheets":[{"properties":{"sheetId":0,"title":"Feuille 1"}},{"properties":{"sheetId":123,"title":"Réponses"}}]}""",
                ),
                "$base/values/$range?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE" to HttpReply(
                    200,
                    """{"values":[["Horodateur","Prénom"],["18/12/2026 20:15:03","Léa"],["19/12/2026 08:00:00","Ana"]]}""",
                ),
                "$base/values/$range%21A%3AA?majorDimension=ROWS&valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=SERIAL_NUMBER" to
                    HttpReply(200, """{"values":[["Horodateur"],[46374.84378472222],[46375.333333333336]]}"""),
            ),
        )
        val intake = OnboardingIntake(cursor = "1:x", lastCheckAt = 5L, sourceKey = onboardingSourceKey(sheetSource))
        val gateway = FakeGateway().apply { seed(sheetSource, intake) }
        val result = assertIs<CheckOutcome.Imported>(checker(started(gateway), http).check()).result

        assertEquals(2, result.created)
        assertEquals(2, gateway.cards().size)
        assertEquals("", gateway.intake().lastErrorCode)
    }

    @Test
    fun aSheetWhoseStoredTabIsDamagedSaysBadAddress() = runBlocking<Unit> {
        val damaged = sheetSource.copy(sourceId = "$sheetId:")
        val gateway = FakeGateway().apply { seed(damaged, null) }
        val http = FakeOnboardingHttp()
        assertEquals(CheckOutcome.Failed("BAD_ADDRESS"), checker(started(gateway), http).check())
        assertTrue(http.requested.isEmpty())
        assertEquals("BAD_ADDRESS", gateway.intake().lastErrorCode)
    }

    @Test
    fun reimportReadsTheWholeForm() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val http = formsHttp(responsesUrl = allResponsesUrl)
        val result = assertIs<CheckOutcome.Imported>(checker(started(gateway), http).reimport()).result
        assertEquals(1, result.created)
        assertTrue(http.requested.isNotEmpty())
        assertTrue(http.requested.none { "filter=" in it })
    }

    /** The admin links another form while the old one is being read: its failure is not stored under the new one. */
    @Test
    fun aFailureOfAFormNoLongerLinkedIsNotRecorded() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val otherSource = formSource.copy(sourceId = otherFormId)
        val otherIntake = OnboardingIntake(sourceKey = onboardingSourceKey(otherSource))
        val http = object : com.eventmanager.app.onboarding.google.OnboardingHttp {
            override suspend fun get(url: String): HttpReply {
                gateway.docs[SOURCE_KEY] = formSourceToMap(otherSource, 2L)
                gateway.docs[INTAKE_KEY] = intakeToMap(otherIntake, 2L)
                gateway.push(CONFIG)
                return HttpReply(403, "{}")
            }
        }
        val service = started(gateway)
        val checker = OnboardingChecker(service, GoogleSheetsReader(http, ZoneId.of("Europe/Zurich")), GoogleFormsReader(http) { now })
        assertEquals(CheckOutcome.NothingToRead, checker.check())
        assertEquals(otherIntake, gateway.intake())
    }

    @Test
    fun nothingIsReadBeforeTheBoardIsLoaded() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val service = OnboardingService(ORG, gateway, clock = { now }, newId = { "n" }, actor = { "Leo" })
        val http = formsHttp()
        assertEquals(CheckOutcome.NothingToRead, checker(service, http).check())
        assertTrue(http.requested.isEmpty())
    }

    // What the board says

    @Test
    fun theStatusShowsTheLastErrorThenTheLastCheckThenNever() {
        val can = CheckAbility.CAN_CHECK
        assertEquals(CheckStatus.Hidden, checkStatus(null, null, CheckAbility.NO_SOURCE, running = false))
        assertEquals(CheckStatus.Running, checkStatus(formSource, linkedIntake, can, running = true))
        assertEquals(
            CheckStatus.Failed("NO_ACCESS"),
            checkStatus(formSource, linkedIntake.copy(lastCheckAt = now, lastErrorCode = "NO_ACCESS"), can, running = false),
        )
        assertEquals(
            CheckStatus.Done(now, 3),
            checkStatus(formSource, linkedIntake.copy(lastCheckAt = now, lastCheckCount = 3), can, running = false),
        )
        assertEquals(CheckStatus.Never, checkStatus(formSource, null, can, running = false))
        assertEquals(CheckStatus.Never, checkStatus(formSource, OnboardingIntake(sourceKey = formKey), can, running = false))
        assertEquals(CheckStatus.Never, checkStatus(formSource, null, CheckAbility.NO_GOOGLE_HERE, running = false))
    }

    @Test
    fun aCheckMadeByTheServerCountsAsDone() {
        val byServer = OnboardingIntake(
            cursor = "c",
            lastCheckAt = now,
            lastCheckBy = OnboardingCheckBy.SERVER,
            lastCheckCount = 2,
            sourceKey = formKey,
        )
        assertEquals(CheckStatus.Done(now, 2), checkStatus(formSource, byServer, CheckAbility.NO_GOOGLE_HERE, running = false))
        val hook = byServer.copy(sourceKey = onboardingSourceKey(hookSource))
        assertEquals(CheckStatus.Done(now, 2), checkStatus(hookSource, hook, CheckAbility.SERVER_ONLY, running = false))
    }

    @Test
    fun aReceptionLinkWaitsForItsFirstAnswer() {
        assertEquals(CheckStatus.WaitingForFirstAnswer, checkStatus(hookSource, null, CheckAbility.SERVER_ONLY, running = false))
    }

    /** Missing consent here is this device's line: the shared state stays, the consent line comes under it. */
    @Test
    fun consentNeededHereIsALocalLineUnderTheSharedState() {
        val done = linkedIntake.copy(lastCheckAt = now)
        val consent = CheckAbility.CONSENT_NEEDED
        val status = checkStatus(formSource, done, consent, running = false)
        assertEquals(CheckStatus.Done(now, 0), status)
        assertEquals(CheckLine(CheckLineKind.CONSENT, actionable = true), localCheckLine(status, consent, "", forms, isOrgAdmin = true))
        // A member cannot give it in the settings: the same line, not a tap.
        assertEquals(CheckLine(CheckLineKind.CONSENT), localCheckLine(status, consent, "", forms, isOrgAdmin = false))
        // Without any check, consent is the state itself, not repeated below.
        val never = checkStatus(formSource, null, consent, running = false)
        assertEquals(CheckStatus.ConsentNeeded, never)
        assertNull(localCheckLine(never, consent, "", forms, isOrgAdmin = true))
        assertEquals(CheckStatus.Running, checkStatus(formSource, done, consent, running = true))
        assertNull(localCheckLine(CheckStatus.Running, consent, "NETWORK", forms, isOrgAdmin = true))
    }

    @Test
    fun aLocalFailureIsShownUnderTheSharedState() {
        val done = CheckStatus.Done(now, 0)
        val can = CheckAbility.CAN_CHECK
        assertNull(localCheckLine(done, can, "", forms, isOrgAdmin = true))
        assertEquals(CheckLine(CheckLineKind.ERROR_NETWORK, error = true, code = "NETWORK"), localCheckLine(done, can, "NETWORK", forms, true))
        assertEquals(CheckLineKind.ERROR_BUSY, localCheckLine(done, can, "HTTP_503", forms, true)?.kind)
        assertEquals(CheckLineKind.ERROR_WRITE, localCheckLine(done, can, "WRITE_FAILED", forms, true)?.kind)
        // No access here is said about this computer's account.
        assertEquals(CheckLine(CheckLineKind.ERROR_ACCESS_HERE, error = true, code = "NO_ACCESS"), localCheckLine(done, can, "NO_ACCESS", forms, true))
        assertNull(localCheckLine(CheckStatus.Hidden, can, "NETWORK", forms, true))
    }

    @Test
    fun aCheckOfAnotherFormDoesNotCount() {
        val old = OnboardingIntake(lastCheckAt = now, lastErrorCode = "NOT_FOUND", sourceKey = onboardingSourceKey(OnboardingSourceKind.GOOGLE_FORMS, otherFormId))
        assertEquals(CheckStatus.Never, checkStatus(formSource, old, CheckAbility.CAN_CHECK, running = false))
        // A failure recorded right after a link keeps the key the link wrote.
        val failedAfterLink = OnboardingIntake(lastCheckAt = now, lastErrorCode = "NOT_FOUND", sourceKey = formKey)
        assertEquals(CheckStatus.Failed("NOT_FOUND"), checkStatus(formSource, failedAfterLink, CheckAbility.CAN_CHECK, running = false))
        // An intake without a key (written before keys existed) still counts.
        val noKey = OnboardingIntake(lastCheckAt = now)
        assertEquals(CheckStatus.Done(now, 0), checkStatus(formSource, noKey, CheckAbility.CAN_CHECK, running = false))
    }

    @Test
    fun everyStatusHasItsLine() {
        fun line(
            status: CheckStatus,
            ability: CheckAbility = CheckAbility.CAN_CHECK,
            kind: OnboardingSourceKind = forms,
            admin: Boolean = true,
            server: Boolean = false,
        ) = checkLine(status, ability, kind, isOrgAdmin = admin, serverKnown = server)

        assertNull(line(CheckStatus.Hidden))
        assertEquals(CheckLine(CheckLineKind.DONE, at = now), line(CheckStatus.Done(now, 1)))
        assertEquals(CheckLine(CheckLineKind.RUNNING), line(CheckStatus.Running))
        assertEquals(CheckLine(CheckLineKind.NEVER), line(CheckStatus.Never))
        // Android never promises a server that is not there.
        assertEquals(CheckLine(CheckLineKind.NEVER_HERE), line(CheckStatus.Never, CheckAbility.NO_GOOGLE_HERE))
        assertEquals(CheckLine(CheckLineKind.NEVER_HERE_SERVER), line(CheckStatus.Never, CheckAbility.NO_GOOGLE_HERE, server = true))
        assertEquals(CheckLine(CheckLineKind.WAITING), line(CheckStatus.WaitingForFirstAnswer, CheckAbility.SERVER_ONLY))
        assertEquals(CheckLine(CheckLineKind.CONSENT, actionable = true), line(CheckStatus.ConsentNeeded, CheckAbility.CONSENT_NEEDED))
        assertEquals(CheckLine(CheckLineKind.CONSENT), line(CheckStatus.ConsentNeeded, CheckAbility.CONSENT_NEEDED, admin = false))
        // A stored NO_ACCESS (an older build shared it) is still read, until the next good check overwrites it.
        assertEquals(CheckLine(CheckLineKind.ERROR_ACCESS, error = true, code = "NO_ACCESS"), line(CheckStatus.Failed("NO_ACCESS")))
        // A stored NO_CONSENT (older data) is never an error, and never a tap on Android or where this device can check.
        assertEquals(CheckLine(CheckLineKind.CONSENT), line(CheckStatus.Failed("NO_CONSENT")))
        assertEquals(CheckLine(CheckLineKind.CONSENT), line(CheckStatus.Failed("NO_CONSENT"), CheckAbility.NO_GOOGLE_HERE))

        fun error(code: String, kind: OnboardingSourceKind = forms, admin: Boolean = true) =
            line(CheckStatus.Failed(code), kind = kind, admin = admin)
        assertEquals(CheckLine(CheckLineKind.ERROR_ACCESS, error = true, code = "NO_ACCESS"), error("NO_ACCESS"))
        assertEquals(CheckLineKind.ERROR_NOT_FOUND, error("NOT_FOUND")?.kind)
        assertEquals(CheckLineKind.ERROR_API, error("API_DISABLED")?.kind)
        assertEquals(CheckLineKind.ERROR_NETWORK, error("NETWORK")?.kind)
        assertEquals(CheckLineKind.ERROR_TAB, error("NO_TAB", sheets)?.kind)
        assertEquals(CheckLineKind.ERROR_ADDRESS, error("BAD_ADDRESS")?.kind)
        assertEquals(CheckLineKind.ERROR_ADDRESS, error("PUBLISHED_LINK")?.kind)
        assertEquals(CheckLineKind.ERROR_TOO_BIG, error("TOO_BIG")?.kind)
        assertEquals(CheckLineKind.ERROR_SHEET_TOO_BIG, error("TOO_BIG", sheets)?.kind)
        assertEquals(CheckLineKind.ERROR_BUSY, error("HTTP_429")?.kind)
        assertEquals(CheckLineKind.ERROR_BUSY, error("HTTP_503")?.kind)
        assertEquals(CheckLineKind.ERROR_WRITE, error("WRITE_FAILED")?.kind)
        assertEquals(CheckLineKind.ERROR_SHEET_SHAPE, error("BAD_SHAPE", sheets)?.kind)
        assertEquals(CheckLine(CheckLineKind.ERROR_OTHER, error = true, code = "BAD_SHAPE"), error("BAD_SHAPE"))
        assertEquals(CheckLine(CheckLineKind.ERROR_OTHER, error = true, code = "HTTP_302"), error("HTTP_302"))
        assertEquals(CheckLine(CheckLineKind.ERROR_OTHER, error = true, code = "NO_BOARD"), error("NO_BOARD"))
        assertTrue(listOf("NO_ACCESS", "NOT_FOUND", "NETWORK", "TOO_BIG", "HTTP_500").all { error(it)!!.error })

        // Lines that ask to link again do so only for the organisation admin.
        for (code in listOf("NO_TAB", "BAD_ADDRESS", "TOO_BIG")) {
            assertTrue(error(code, admin = true)!!.actionable, code)
            assertFalse(error(code, admin = false)!!.actionable, code)
        }
        assertFalse(error("TOO_BIG", sheets)!!.actionable)
        assertFalse(error("NO_ACCESS")!!.actionable)
    }

    @Test
    fun aCheckOlderThanADayIsNoLongerShownAsFresh() {
        val day = 86_400_000L
        assertTrue(checkIsFresh(now - 60_000L, now))
        assertTrue(checkIsFresh(now - day + 1, now))
        assertFalse(checkIsFresh(now - day, now))
        assertFalse(checkIsFresh(now - 3 * day, now))
        // Another device's clock ahead: still fresh.
        assertTrue(checkIsFresh(now + 60_000L, now))
    }

    @Test
    fun onlyFailuresEveryDeviceWouldGetAreShared() {
        for (code in listOf("NOT_FOUND", "NO_TAB", "BAD_ADDRESS", "PUBLISHED_LINK", "API_DISABLED", "BAD_SHAPE", "TOO_BIG")) {
            assertTrue(isDeviceSharedFailure(code), code)
        }
        for (code in listOf("NO_ACCESS", "NO_CONSENT", "NETWORK", "HTTP_429", "HTTP_503", "HTTP_302", "WRITE_FAILED", "")) {
            assertFalse(isDeviceSharedFailure(code), code)
        }
    }

    /** No network on this computer: nothing is stored, the others keep seeing the last good check. */
    @Test
    fun noAnswerLeavesTheSharedIntakeUnchanged() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(0, "")))
        assertEquals(CheckOutcome.Failed("NETWORK"), checker(started(gateway), http).check())
        assertEquals(linkedIntake, gateway.intake())
        val busy = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(503, "<html>")))
        assertEquals(CheckOutcome.Failed("HTTP_503"), checker(started(gateway), busy).check())
        assertEquals(linkedIntake, gateway.intake())
    }

    /** A token refused on this computer (revoked, expired): sign in again here; nothing is stored. */
    @Test
    fun aRefusedTokenAsksForConsentAndLeavesTheIntakeUnchanged() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(401, """{"error":{"status":"UNAUTHENTICATED"}}""")))
        assertEquals(CheckOutcome.ConsentNeeded, checker(started(gateway), http).check())
        val refresh = FakeOnboardingHttp(mutableMapOf(formUrl to replyForFailure(java.io.IOException("x", TokenResponseException()))))
        assertEquals(CheckOutcome.ConsentNeeded, checker(started(gateway), refresh).check())
        assertEquals(linkedIntake, gateway.intake())
    }

    @Test
    fun aThrownCallIsNoAnswerUnlessTheTokenWasRefused() {
        assertEquals("NO_CONSENT", googleErrorCode(replyForFailure(TokenResponseException())))
        assertEquals("NO_CONSENT", googleErrorCode(replyForFailure(RuntimeException(TokenResponseException()))))
        assertEquals("NETWORK", googleErrorCode(replyForFailure(java.net.SocketTimeoutException())))
    }

    /** Cards that could not be written here: the intake, cursor included, stays as it was. */
    @Test
    fun aCheckWhoseWritesFailedStoresNothing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
        gateway.deniedPaths += "$PEOPLE/${responseDocId(OnboardingSourceKind.GOOGLE_FORMS, formId, "ACYDBNa")}"
        val result = assertIs<CheckOutcome.Imported>(checker(started(gateway), formsHttp()).check()).result
        assertEquals(1, result.failed)
        assertEquals(linkedIntake, gateway.intake())
    }

    @Test
    fun theAgeOfACheckIsRoundedDown() {
        assertEquals(CheckAge.JustNow, checkAge(now, now))
        assertEquals(CheckAge.JustNow, checkAge(now - 59_999, now))
        assertEquals(CheckAge.JustNow, checkAge(now + 5_000, now))
        assertEquals(CheckAge.Minutes(1), checkAge(now - 60_000, now))
        assertEquals(CheckAge.Minutes(2), checkAge(now - 179_999, now))
        assertEquals(CheckAge.Minutes(59), checkAge(now - 3_599_999, now))
        assertEquals(CheckAge.Hours(1), checkAge(now - 3_600_000, now))
        assertEquals(CheckAge.Hours(23), checkAge(now - 86_399_999, now))
        assertEquals(CheckAge.Days(1), checkAge(now - 86_400_000, now))
        assertEquals(CheckAge.Days(40), checkAge(now - 40 * 86_400_000L, now))
        // Another device's clock far ahead: still "just now", never a negative age.
        assertEquals(CheckAge.JustNow, checkAge(now + 3_600_000, now))
    }

    @Test
    fun theAgeSentenceFollowsTheCount() {
        assertEquals(CheckAgeSentence.NOW to 0L, checkAgeSentence(CheckAge.JustNow))
        assertEquals(CheckAgeSentence.MINUTES_ONE to 1L, checkAgeSentence(CheckAge.Minutes(1)))
        assertEquals(CheckAgeSentence.MINUTES_MANY to 2L, checkAgeSentence(CheckAge.Minutes(2)))
        assertEquals(CheckAgeSentence.HOURS_ONE to 1L, checkAgeSentence(CheckAge.Hours(1)))
        assertEquals(CheckAgeSentence.HOURS_MANY to 23L, checkAgeSentence(CheckAge.Hours(23)))
        assertEquals(CheckAgeSentence.DAYS_ONE to 1L, checkAgeSentence(CheckAge.Days(1)))
        assertEquals(CheckAgeSentence.DAYS_MANY to 40L, checkAgeSentence(CheckAge.Days(40)))
    }

    // A question added to the form after it was linked (Task 12)

    private val formWithVille = """
        {"formId":"$formId","info":{"title":"Bénévoles"},
         "items":[{"itemId":"a1","title":"Prénom","questionItem":{"question":{"questionId":"1111aaaa","textQuestion":{}}}},
                  {"itemId":"a2","title":"Ville","questionItem":{"question":{"questionId":"2222bbbb","textQuestion":{}}}}]}
    """.trimIndent()

    @Test
    fun aNewQuestionReachesTheSourceOnlyThroughTheOrganisationAdmin() = runBlocking<Unit> {
        for (admin in listOf(false, true)) {
            val gateway = FakeGateway().apply { seed(formSource, linkedIntake) }
            val http = formsHttp().apply { replies[formUrl] = HttpReply(200, formWithVille) }
            val service = started(gateway)
            var asked = 0
            val checker = OnboardingChecker(
                service,
                GoogleSheetsReader(http, ZoneId.of("Europe/Zurich")),
                GoogleFormsReader(http) { now },
                mayWriteSource = { asked++; admin },
            )

            assertIs<CheckOutcome.Imported>(checker.check())

            val stored = formSourceFromMap(gateway.docs.getValue(SOURCE_KEY))!!.questions.map { it.key }
            assertEquals(if (admin) listOf("1111aaaa", "2222bbbb") else listOf("1111aaaa"), stored, "admin $admin")
            assertEquals(1, asked)
            // Without a new question the admin is not even asked.
            gateway.push(CONFIG)
            if (admin) {
                checker.check()
                assertEquals(1, asked)
            }
        }
    }
}
