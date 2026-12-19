package com.eventmanager.app.onboarding

import com.eventmanager.app.data.drive.UnsupportedGoogleUserApiAuth
import com.eventmanager.app.onboarding.google.GoogleSheetsReader
import com.eventmanager.app.onboarding.google.GoogleUserHttp
import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.ReadResult
import com.eventmanager.app.onboarding.google.SheetRef
import com.eventmanager.app.onboarding.google.googleErrorCode
import com.eventmanager.app.onboarding.google.parseSheetAddress
import com.eventmanager.app.onboarding.google.sheetRefOf
import kotlinx.coroutines.runBlocking
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** No test calls Google: every answer is canned in [FakeOnboardingHttp]. */
class GoogleSheetsReaderTest {
    private val id = "1AbCdEfGhIjKlMnOpQrStUvWxYz_0123456789-ab"
    private val zone = ZoneId.of("Europe/Zurich")
    private val now = 1_766_000_000_000L

    private fun metaUrl(spreadsheetId: String = id) =
        "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId?fields=properties.title,sheets.properties(sheetId,title)"

    private fun valuesUrl(encodedRange: String, spreadsheetId: String = id) =
        "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId/values/$encodedRange" +
            "?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE"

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

    private val firstTab = """
        {"range":"'Feuille 1'!A1:Z1000","majorDimension":"ROWS","values":[["Nom"],["Zoé"]]}
    """.trimIndent()

    private fun reader(http: FakeOnboardingHttp) = GoogleSheetsReader(http, { now }, zone)

    private fun ok(result: ReadResult): ImportBatch = assertIs<ReadResult.Ok>(result).batch

    private fun failed(result: ReadResult): String = assertIs<ReadResult.Failed>(result).code

    @Test
    fun addressesAreRead() {
        val ref = parseSheetAddress("https://docs.google.com/spreadsheets/d/$id/edit#gid=123")
        assertEquals(SheetRef(id, 123), ref)
        assertEquals(SheetRef(id, 5), parseSheetAddress("https://docs.google.com/spreadsheets/d/$id/edit?gid=5#gid=5"))
        assertEquals(SheetRef(id, 7), parseSheetAddress("https://docs.google.com/spreadsheets/d/$id/edit?usp=sharing&gid=7"))
        assertEquals(SheetRef(id, 0), parseSheetAddress(id))
        assertEquals(SheetRef(id, 0), parseSheetAddress("  https://docs.google.com/spreadsheets/d/$id/edit  "))
        assertNull(parseSheetAddress("https://example.org"))
        assertNull(parseSheetAddress(""))
        assertNull(parseSheetAddress("short_id"))
        assertNull(parseSheetAddress("https://docs.google.com/forms/d/$id/edit"))
        assertEquals(ref, sheetRefOf(ref!!.sourceId))
        assertEquals("$id:123", ref.sourceId)
        assertNull(sheetRefOf("$id:x"))
        assertNull(sheetRefOf("nothing"))
    }

    @Test
    fun theTabOfTheAddressIsRead() = runBlocking<Unit> {
        val http = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, meta),
                valuesUrl("%27R%C3%A9ponses%27") to HttpReply(200, responses),
            ),
        )
        val batch = ok(reader(http).read(SheetRef(id, 123)))
        assertEquals(OnboardingSourceKind.GOOGLE_SHEETS, batch.kind)
        assertEquals("$id:123", batch.sourceId)
        assertEquals("Inscriptions 2027", batch.title)
        assertEquals(listOf("Prénom", "Nom", "E-mail"), batch.questions.map { it.key })
        assertEquals(listOf(metaUrl(), valuesUrl("%27R%C3%A9ponses%27")), http.requested)
    }

    @Test
    fun theFirstTabIsTheFallbackForGidZero() = runBlocking<Unit> {
        val noZero = """{"properties":{"title":"T"},"sheets":[{"properties":{"sheetId":456,"title":"Feuille 1"}}]}"""
        val http = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, noZero),
                valuesUrl("%27Feuille%201%27") to HttpReply(200, firstTab),
            ),
        )
        val batch = ok(reader(http).read(SheetRef(id, 0)))
        assertEquals(listOf("Nom"), batch.questions.map { it.key })
        assertEquals(1, batch.responses.size)
    }

    @Test
    fun anUnknownTabIsNotFound() = runBlocking<Unit> {
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, meta)))
        assertEquals("NOT_FOUND", failed(reader(http).read(SheetRef(id, 999))))
        assertEquals(listOf(metaUrl()), http.requested)
        val empty = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, """{"properties":{"title":"T"},"sheets":[]}""")))
        assertEquals("NOT_FOUND", failed(reader(empty).read(SheetRef(id, 0))))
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
        val http = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, meta),
                valuesUrl("%27R%C3%A9ponses%27") to HttpReply(200, responses),
            ),
        )
        val batch = ok(reader(http).read(SheetRef(id, 123)))
        assertEquals(
            listOf("18/12/2026 20:15:03", "18/12/2026 20:15:03#2", "19/12/2026 08:00:00"),
            batch.responses.map { it.responseId },
        )
        assertEquals(listOf("Prénom" to "Léa", "Nom" to "Muller", "E-mail" to "lea@example.org"), batch.responses[0].answers)
        assertEquals(listOf("Prénom" to "Noé", "Nom" to "Favre"), batch.responses[1].answers)
        assertEquals(listOf("Prénom" to "Ana", "E-mail" to "ana@example.org"), batch.responses[2].answers)
        assertEquals(parseTimestamp("18/12/2026 20:15:03", zone), batch.responses[0].receivedAt)
        assertEquals("4:19/12/2026 08:00:00", batch.cursor)
        assertTrue(batch.timestamped)
    }

    @Test
    fun aRefusedSheetSaysNoAccess() = runBlocking<Unit> {
        val refused = """{"error":{"code":403,"message":"The caller does not have permission","status":"PERMISSION_DENIED"}}"""
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(403, refused)))
        assertEquals("NO_ACCESS", failed(reader(http).read(SheetRef(id, 0))))
        val expired = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(401, "{}")))
        assertEquals("NO_ACCESS", failed(reader(expired).read(SheetRef(id, 0))))
        val scope = """{"error":{"code":403,"status":"PERMISSION_DENIED","details":[{"reason":"ACCESS_TOKEN_SCOPE_INSUFFICIENT"}]}}"""
        val noConsent = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(403, scope)))
        assertEquals("NO_ACCESS", failed(reader(noConsent).read(SheetRef(id, 0))))
        // Refused on the second call too.
        val values = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, meta),
                valuesUrl("%27R%C3%A9ponses%27") to HttpReply(403, refused),
            ),
        )
        assertEquals("NO_ACCESS", failed(reader(values).read(SheetRef(id, 123))))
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
    }

    @Test
    fun noAnswerIsANetworkError() = runBlocking<Unit> {
        val http = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(0, "")))
        assertEquals("NETWORK", failed(reader(http).read(SheetRef(id, 0))))
    }

    @Test
    fun garbageIsABadShape() = runBlocking<Unit> {
        val garbage = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, "<html>not json</html>")))
        assertEquals("BAD_SHAPE", failed(reader(garbage).read(SheetRef(id, 0))))
        val noSheets = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, """{"properties":{"title":"T"}}""")))
        assertEquals("BAD_SHAPE", failed(reader(noSheets).read(SheetRef(id, 0))))
        val wrongType = FakeOnboardingHttp(mutableMapOf(metaUrl() to HttpReply(200, """{"sheets":"x"}""")))
        assertEquals("BAD_SHAPE", failed(reader(wrongType).read(SheetRef(id, 0))))
        val emptyTab = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, meta),
                valuesUrl("%27Feuille%201%27") to HttpReply(200, """{"range":"'Feuille 1'!A1:Z1000","majorDimension":"ROWS"}"""),
            ),
        )
        assertEquals("BAD_SHAPE", failed(reader(emptyTab).read(SheetRef(id, 0))))
        val blankHeader = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, meta),
                valuesUrl("%27Feuille%201%27") to HttpReply(200, """{"values":[["",""],["a","b"]]}"""),
            ),
        )
        assertEquals("BAD_SHAPE", failed(reader(blankHeader).read(SheetRef(id, 0))))
        val badValues = FakeOnboardingHttp(
            mutableMapOf(
                metaUrl() to HttpReply(200, meta),
                valuesUrl("%27Feuille%201%27") to HttpReply(200, """{"values":[{"a":1}]}"""),
            ),
        )
        assertEquals("BAD_SHAPE", failed(reader(badValues).read(SheetRef(id, 0))))
    }

    @Test
    fun everyErrorIsACode() {
        val replies = listOf(0, 400, 401, 403, 404, 409, 429, 500, 502, 503).map { HttpReply(it, "Message from Google: <b>no</b>") }
        for (reply in replies) {
            val code = googleErrorCode(reply)
            assertTrue(Regex("^[A-Z0-9_]+$").matches(code), "code $code")
        }
    }

    @Test
    fun nothingButGoogleIsEverCalled() = runBlocking<Unit> {
        assertEquals(HttpReply(0, ""), GoogleUserHttp(UnsupportedGoogleUserApiAuth()).get("https://example.org/x"))
        // No credential: Google itself is not called either.
        assertEquals(HttpReply(0, ""), GoogleUserHttp(UnsupportedGoogleUserApiAuth()).get(metaUrl()))
        assertEquals(
            HttpReply(0, ""),
            GoogleUserHttp(UnsupportedGoogleUserApiAuth()).get("https://sheets.googleapis.com.example.org/v4/spreadsheets/x"),
        )
    }
}
