package com.eventmanager.app.onboarding

import com.eventmanager.app.data.drive.DriveConsentResult
import com.eventmanager.app.data.drive.GoogleUserApiAuth
import com.eventmanager.app.data.drive.UnsupportedGoogleUserApiAuth
import com.eventmanager.app.onboarding.google.GoogleSheetsReader
import com.eventmanager.app.onboarding.google.GoogleUserHttp
import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.ONBOARDING_HTTP_MAX_BYTES
import com.eventmanager.app.onboarding.google.ReadResult
import com.eventmanager.app.onboarding.google.STATUS_NO_CREDENTIAL
import com.eventmanager.app.onboarding.google.STATUS_TOO_BIG
import com.eventmanager.app.onboarding.google.SheetRef
import com.eventmanager.app.onboarding.google.googleErrorCode
import com.eventmanager.app.onboarding.google.parseSheetAddress
import com.eventmanager.app.onboarding.google.readLimited
import com.eventmanager.app.onboarding.google.sheetRefOf
import com.google.api.client.http.HttpRequestInitializer
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** No test calls Google: every answer is canned in [FakeOnboardingHttp]. */
class GoogleSheetsReaderTest {
    private val id = "1AbCdEfGhIjKlMnOpQrStUvWxYz_0123456789-ab"
    private val zone = ZoneId.of("Europe/Zurich")

    private fun metaUrl(spreadsheetId: String = id) =
        "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId?fields=properties(title,timeZone),sheets.properties(sheetId,title)"

    private fun valuesUrl(encodedRange: String, spreadsheetId: String = id) =
        "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId/values/$encodedRange" +
            "?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE"

    /** Column A of the same tab, unformatted: `{range}!A:A`. */
    private fun serialsUrl(encodedRange: String, spreadsheetId: String = id) =
        "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId/values/$encodedRange%21A%3AA" +
            "?majorDimension=ROWS&valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=SERIAL_NUMBER"

    private val reponses = "%27R%C3%A9ponses%27"
    private val feuille1 = "%27Feuille%201%27"

    private val meta = """
        {"properties":{"title":"Inscriptions 2027"},
         "sheets":[
           {"properties":{"sheetId":0,"title":"Feuille 1"}},
           {"properties":{"sheetId":123,"title":"Réponses"}}
         ]}
    """.trimIndent()

    private val responses = """
        {"range":"'Réponses'!A1:Z1000","majorDimension":"ROWS","values":[
          ["Horodateur","Prénom","Nom","E-mail"],
          ["18/12/2026 20:15:03","Léa","Muller","lea@example.org"],
          ["18/12/2026 20:15:03","Noé","Favre"],
          [],
          ["19/12/2026 08:00:00","Ana","","ana@example.org"]
        ]}
    """.trimIndent()

    /** Column A of [responses] unformatted: date-times as serial numbers. */
    private val responseSerials = """
        {"range":"'Réponses'!A1:A1000","majorDimension":"ROWS","values":[
          ["Horodateur"],[46374.84378472222],[46374.84378472222],[],[46375.333333333336]
        ]}
    """.trimIndent()

    private val firstTab = """
        {"range":"'Feuille 1'!A1:Z1000","majorDimension":"ROWS","values":[["Nom"],["Zoé"]]}
    """.trimIndent()

    private val firstTabSerials = """{"values":[["Nom"],["Zoé"]]}"""

    private fun reader(http: FakeOnboardingHttp) = GoogleSheetsReader(http, zone)

    private fun ok(result: ReadResult): ImportBatch = assertIs<ReadResult.Ok>(result).batch

    private fun failed(result: ReadResult): String = assertIs<ReadResult.Failed>(result).code

    private fun responsesHttp() = FakeOnboardingHttp(
        mutableMapOf(
            metaUrl() to HttpReply(200, meta),
            valuesUrl(reponses) to HttpReply(200, responses),
            serialsUrl(reponses) to HttpReply(200, responseSerials),
        ),
    )

    @Test
    fun addressesAreRead() {
        val ref = parseSheetAddress("https://docs.google.com/spreadsheets/d/$id/edit#gid=123")
        assertEquals(SheetRef(id, 123), ref)
        assertEquals(SheetRef(id, 5), parseSheetAddress("https://docs.google.com/spreadsheets/d/$id/edit?gid=5#gid=5"))
        assertEquals(SheetRef(id, 7), parseSheetAddress("https://docs.google.com/spreadsheets/d/$id/edit?usp=sharing&gid=7"))
        assertEquals(SheetRef(id, 0), parseSheetAddress("https://docs.google.com/spreadsheets/d/$id/edit#gid=0"))
        // No gid in the address: the tab is resolved when reading.
        assertEquals(SheetRef(id, null), parseSheetAddress(id))
        assertEquals(SheetRef(id, null), parseSheetAddress("  https://docs.google.com/spreadsheets/d/$id/edit  "))
        // A second signed-in account.
        assertEquals(SheetRef(id, 9), parseSheetAddress("https://docs.google.com/spreadsheets/u/1/d/$id/edit#gid=9"))
        assertNull(parseSheetAddress("https://example.org"))
        assertNull(parseSheetAddress(""))
        assertNull(parseSheetAddress("short_id"))
        assertNull(parseSheetAddress("https://docs.google.com/forms/d/$id/edit"))
        // A gid too large for a Long is not tab 0.
        assertNull(parseSheetAddress("https://docs.google.com/spreadsheets/d/$id/edit#gid=99999999999999999999"))
        assertEquals(ref, sheetRefOf(ref!!.sourceId))
        assertEquals("$id:123", ref.sourceId)
        assertEquals(SheetRef(id, 0), sheetRefOf("$id:0"))
        assertNull(sheetRefOf("$id:x"))
        assertNull(sheetRefOf("$id:"))
        assertNull(sheetRefOf("$id:99999999999999999999"))
        assertNull(sheetRefOf("nothing"))
    }

    @Test
    fun theTabOfTheAddressIsRead() = runBlocking<Unit> {
        val http = responsesHttp()
        val batch = ok(reader(http).read(SheetRef(id, 123)))
        assertEquals(OnboardingSourceKind.GOOGLE_SHEETS, batch.kind)
        assertEquals("$id:123", batch.sourceId)
        assertEquals("Inscriptions 2027", batch.title)
        assertEquals(listOf("Prénom", "Nom", "E-mail"), batch.questions.map { it.key })
        assertEquals(listOf(metaUrl(), valuesUrl(reponses), serialsUrl(reponses)), http.requested)
    }

    @Test
    fun withoutAGidTheFirstTabIsReadAndItsIdIsKept() = runBlocking<Unit> {
        val noZero = """{"properties":{"title":"T"},"sheets":[{"properties":{"sheetId":456,"title":"Feuille 1"}},""" +
            """{"properties":{"sheetId":0,"title":"Autre"}}]}"""
        val http = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, noZero),
                valuesUrl(feuille1) to HttpReply(200, firstTab),
                serialsUrl(feuille1) to HttpReply(200, firstTabSerials),
            ),
        )
        val batch = ok(reader(http).read(SheetRef(id, null)))
        assertEquals("$id:456", batch.sourceId, "the resolved tab, not 0")
        assertEquals(listOf("Nom"), batch.questions.map { it.key })
        assertEquals(1, batch.responses.size)
    }

    @Test
    fun aTabThatIsGoneIsNeverReplacedByTheFirstOne() = runBlocking<Unit> {
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, meta)))
        assertEquals("NO_TAB", failed(reader(http).read(SheetRef(id, 999))))
        assertEquals(listOf(metaUrl()), http.requested)
        val noZero = """{"properties":{"title":"T"},"sheets":[{"properties":{"sheetId":456,"title":"Feuille 1"}}]}"""
        val gidZero = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, noZero)))
        assertEquals("NO_TAB", failed(reader(gidZero).read(SheetRef(id, 0))))
        val empty = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, """{"properties":{"title":"T"},"sheets":[]}""")))
        assertEquals("NO_TAB", failed(reader(empty).read(SheetRef(id, null))))
    }

    @Test
    fun aBadRefIsRefusedBeforeAnyCall() = runBlocking<Unit> {
        val http = FakeOnboardingHttp()
        assertEquals("BAD_ADDRESS", failed(reader(http).read(SheetRef("short", 0))))
        assertEquals("BAD_ADDRESS", failed(reader(http).read(SheetRef("$id/../x", 0))))
        assertEquals("BAD_ADDRESS", failed(reader(http).read(SheetRef(id, -1))))
        assertEquals(emptyList(), http.requested)
    }

    @Test
    fun aTabNameWithASpaceAndAQuoteIsQuoted() = runBlocking<Unit> {
        val quoted = """{"properties":{"title":"T"},"sheets":[{"properties":{"sheetId":9,"title":"Réponses d'été"}}]}"""
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, quoted)))
        reader(http).read(SheetRef(id, 9))
        assertEquals(2, http.requested.size)
        assertTrue(http.requested[1].contains("%27R%C3%A9ponses%20d%27%27%C3%A9t%C3%A9%27"), "range is quoted and encoded")
    }

    @Test
    fun rowsBecomeResponsesWithTimestampIds() = runBlocking<Unit> {
        val batch = ok(reader(responsesHttp()).read(SheetRef(id, 123)))
        assertEquals(listOf("t4006786503", "t4006786503#2", "t4006828800"), batch.responses.map { it.responseId })
        assertEquals(listOf("Prénom" to "Léa", "Nom" to "Muller", "E-mail" to "lea@example.org"), batch.responses[0].answers)
        assertEquals(listOf("Prénom" to "Noé", "Nom" to "Favre"), batch.responses[1].answers)
        assertEquals(listOf("Prénom" to "Ana", "E-mail" to "ana@example.org"), batch.responses[2].answers)
        assertEquals(parseTimestamp("18/12/2026 20:15:03", zone), batch.responses[0].receivedAt)
        assertEquals("4:t4006828800", batch.cursor)
        assertTrue(batch.timestamped)
    }

    @Test
    fun timesAreReadInTheSpreadsheetsTimeZone() = runBlocking<Unit> {
        val inNewYork = meta.replace(""""title":"Inscriptions 2027"""", """"title":"Inscriptions 2027","timeZone":"America/New_York"""")
        val http = responsesHttp().apply { replies[metaUrl()] = HttpReply(200, inNewYork) }
        val batch = ok(reader(http).read(SheetRef(id, 123)))
        assertEquals(parseTimestamp("18/12/2026 20:15:03", ZoneId.of("America/New_York")), batch.responses[0].receivedAt)
        // Ids never depend on the zone.
        assertEquals(listOf("t4006786503", "t4006786503#2", "t4006828800"), batch.responses.map { it.responseId })

        val unknown = meta.replace(""""title":"Inscriptions 2027"""", """"title":"Inscriptions 2027","timeZone":"Mars/Olympus"""")
        val fallback = ok(reader(responsesHttp().apply { replies[metaUrl()] = HttpReply(200, unknown) }).read(SheetRef(id, 123)))
        assertEquals(parseTimestamp("18/12/2026 20:15:03", zone), fallback.responses[0].receivedAt)
    }

    @Test
    fun theSheetZoneFallsBackToTheReadersZone() {
        val utc = java.time.ZoneOffset.UTC
        assertEquals(ZoneId.of("Europe/Paris"), com.eventmanager.app.onboarding.google.sheetZone("Europe/Paris", utc))
        assertEquals(ZoneId.of("GMT-07:00"), com.eventmanager.app.onboarding.google.sheetZone("GMT-07:00", utc))
        for (bad in listOf(null, "", "  ", "Mars/Olympus", "europe/paris?")) {
            assertEquals(utc, com.eventmanager.app.onboarding.google.sheetZone(bad, utc), bad.toString())
        }
    }

    @Test
    fun anotherDisplayFormatGivesTheSameIds() = runBlocking<Unit> {
        val american = responses
            .replace("18/12/2026 20:15:03", "12/18/2026 8:15:03 PM")
            .replace("19/12/2026 08:00:00", "2026-12-19 08:00")
        val http = responsesHttp().apply { replies[valuesUrl(reponses)] = HttpReply(200, american) }
        val before = ok(reader(responsesHttp()).read(SheetRef(id, 123)))
        val after = ok(reader(http).read(SheetRef(id, 123)))
        assertEquals(before.responses.map { it.responseId }, after.responses.map { it.responseId })
        assertEquals(before.cursor, after.cursor)
    }

    @Test
    fun aTextFirstColumnKeepsTheTextRule() = runBlocking<Unit> {
        val text = """{"values":[["Horodateur"],["18/12/2026 20:15:03"],["18/12/2026 20:15:03"],[],["19/12/2026 08:00:00"]]}"""
        val http = responsesHttp().apply { replies[serialsUrl(reponses)] = HttpReply(200, text) }
        val batch = ok(reader(http).read(SheetRef(id, 123)))
        assertEquals(
            listOf("18/12/2026 20:15:03", "18/12/2026 20:15:03#2", "19/12/2026 08:00:00"),
            batch.responses.map { it.responseId },
        )
    }

    @Test
    fun theUnformattedReadIsCheckedLikeTheOthers() = runBlocking<Unit> {
        val refused = responsesHttp().apply { replies[serialsUrl(reponses)] = HttpReply(429, "busy") }
        assertEquals("HTTP_429", failed(reader(refused).read(SheetRef(id, 123))))
        val garbage = responsesHttp().apply { replies[serialsUrl(reponses)] = HttpReply(200, "[1,2]") }
        assertEquals("BAD_SHAPE", failed(reader(garbage).read(SheetRef(id, 123))))
    }

    @Test
    fun aRefusedSheetSaysNoAccess() = runBlocking<Unit> {
        val refused = """{"error":{"code":403,"message":"The caller does not have permission","status":"PERMISSION_DENIED"}}"""
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(403, refused)))
        assertEquals("NO_ACCESS", failed(reader(http).read(SheetRef(id, 0))))
        // A refused token is this device's problem: sign in or consent again.
        val expired = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(401, "{}")))
        assertEquals("NO_CONSENT", failed(reader(expired).read(SheetRef(id, 0))))
        // Refused on the second call too.
        val values = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, meta),
                valuesUrl(reponses) to HttpReply(403, refused),
            ),
        )
        assertEquals("NO_ACCESS", failed(reader(values).read(SheetRef(id, 123))))
    }

    @Test
    fun aMissingConsentIsNotAMissingAccess() = runBlocking<Unit> {
        val scope = """{"error":{"code":403,"message":"Request had insufficient authentication scopes.",""" +
            """"status":"PERMISSION_DENIED","details":[{"reason":"ACCESS_TOKEN_SCOPE_INSUFFICIENT"}]}}"""
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(403, scope)))
        assertEquals("NO_CONSENT", failed(reader(http).read(SheetRef(id, 0))))
        assertEquals("NO_CONSENT", googleErrorCode(HttpReply(403, """{"error":{"errors":[{"reason":"insufficientPermissions"}]}}""")))
        assertEquals(
            "NO_CONSENT",
            googleErrorCode(HttpReply(403, "{}", authenticate = "Bearer realm=\"https://accounts.google.com/\", error=\"insufficient_scope\"")),
        )
        assertEquals("NO_ACCESS", googleErrorCode(HttpReply(403, """{"error":{"status":"PERMISSION_DENIED"}}""")))
        assertEquals("NO_CONSENT", googleErrorCode(HttpReply(401, "ACCESS_TOKEN_SCOPE_INSUFFICIENT")))
    }

    @Test
    fun anUnknownSpreadsheetIsNotFound() = runBlocking<Unit> {
        assertEquals("NOT_FOUND", failed(reader(FakeOnboardingHttp()).read(SheetRef(id, 0))))
    }

    @Test
    fun aDisabledApiSaysSo() = runBlocking<Unit> {
        val disabled = """{"error":{"code":403,"message":"Google Sheets API has not been used in project 12 before or it is disabled.",""" +
            """"status":"PERMISSION_DENIED","details":[{"reason":"SERVICE_DISABLED"}]}}"""
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(403, disabled)))
        assertEquals("API_DISABLED", failed(reader(http).read(SheetRef(id, 0))))
        assertEquals("API_DISABLED", googleErrorCode(HttpReply(403, """{"error":{"errors":[{"reason":"accessNotConfigured"}]}}""")))
        // Only a 403 says the API is disabled.
        assertEquals("NOT_FOUND", googleErrorCode(HttpReply(404, "SERVICE_DISABLED")))
    }

    @Test
    fun busyOrBrokenGoogleSaysRetryLaterAsACode() = runBlocking<Unit> {
        val busy = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(429, """{"error":{"message":"Quota exceeded"}}""")))
        assertEquals("HTTP_429", failed(reader(busy).read(SheetRef(id, 0))))
        val broken = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(503, "<html>Service Unavailable</html>")))
        assertEquals("HTTP_503", failed(reader(broken).read(SheetRef(id, 0))))
        assertEquals("HTTP_500", googleErrorCode(HttpReply(500, "")))
        // Redirects are not followed: they come back as their own code.
        assertEquals("HTTP_302", googleErrorCode(HttpReply(302, "")))
    }

    @Test
    fun noAnswerIsANetworkError() = runBlocking<Unit> {
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(0, "")))
        assertEquals("NETWORK", failed(reader(http).read(SheetRef(id, 0))))
    }

    @Test
    fun aHugeAnswerIsRefused() = runBlocking<Unit> {
        assertEquals(20 * 1024 * 1024, ONBOARDING_HTTP_MAX_BYTES)
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(STATUS_TOO_BIG, "")))
        assertEquals("TOO_BIG", failed(reader(http).read(SheetRef(id, 0))))
        val bytes = ByteArray(10) { it.toByte() }
        assertContentEquals(bytes, readLimited(ByteArrayInputStream(bytes), 10))
        assertNull(readLimited(ByteArrayInputStream(bytes), 9))
        assertContentEquals(ByteArray(0), readLimited(ByteArrayInputStream(ByteArray(0)), 9))
    }

    @Test
    fun garbageIsABadShape() = runBlocking<Unit> {
        val garbage = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, "<html>not json</html>")))
        assertEquals("BAD_SHAPE", failed(reader(garbage).read(SheetRef(id, 0))))
        val noSheets = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, """{"properties":{"title":"T"}}""")))
        assertEquals("BAD_SHAPE", failed(reader(noSheets).read(SheetRef(id, 0))))
        val wrongType = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, """{"sheets":"x"}""")))
        assertEquals("BAD_SHAPE", failed(reader(wrongType).read(SheetRef(id, 0))))
        fun firstTabWith(body: String) = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, meta),
                valuesUrl(feuille1) to HttpReply(200, body),
                serialsUrl(feuille1) to HttpReply(200, firstTabSerials),
            ),
        )
        val emptyTab = firstTabWith("""{"range":"'Feuille 1'!A1:Z1000","majorDimension":"ROWS"}""")
        assertEquals("BAD_SHAPE", failed(reader(emptyTab).read(SheetRef(id, 0))))
        val blankHeader = firstTabWith("""{"values":[["",""],["a","b"]]}""")
        assertEquals("BAD_SHAPE", failed(reader(blankHeader).read(SheetRef(id, 0))))
        val badValues = firstTabWith("""{"values":[{"a":1}]}""")
        assertEquals("BAD_SHAPE", failed(reader(badValues).read(SheetRef(id, 0))))
    }

    @Test
    fun everyErrorIsACode() {
        val statuses = listOf(STATUS_TOO_BIG, STATUS_NO_CREDENTIAL, 0, 301, 400, 401, 403, 404, 409, 429, 500, 502, 503)
        for (status in statuses) {
            val code = googleErrorCode(HttpReply(status, "Message from Google: <b>no</b>", authenticate = "x y"))
            assertTrue(Regex("^[A-Z0-9_]+$").matches(code), "code $code")
        }
    }

    /** Fails the test as soon as anyone asks for the credential. */
    private class NoCredentialAllowed : GoogleUserApiAuth {
        override val isSupported = true
        override fun grantedScopes(): Set<String> = emptySet()
        override fun requestInitializer(): HttpRequestInitializer? = fail("the credential was loaded for a non-Google address")
        override suspend fun requestDriveConsent(): DriveConsentResult = fail("no consent")
        override suspend fun requestScopes(scopes: List<String>): DriveConsentResult = fail("no consent")
    }

    @Test
    fun nothingButGoogleIsEverCalled() = runBlocking<Unit> {
        val http = GoogleUserHttp(NoCredentialAllowed())
        for (url in listOf(
            "https://example.org/x",
            "https://sheets.googleapis.com.example.org/v4/spreadsheets/x",
            "http://sheets.googleapis.com/v4/spreadsheets/x",
            "https://sheets.googleapis.com@example.org/x",
            "https://www.googleapis.com/drive/v3/files",
        )) {
            assertEquals(HttpReply(0, ""), http.get(url), url)
        }
        // No credential: Google itself is not called either, and it is this device's problem (sign in again).
        assertEquals(HttpReply(STATUS_NO_CREDENTIAL, ""), GoogleUserHttp(UnsupportedGoogleUserApiAuth()).get(metaUrl()))
    }
}
