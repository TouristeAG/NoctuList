package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.FORMS_CURSOR_MARGIN_MS
import com.eventmanager.app.onboarding.google.FormAddress
import com.eventmanager.app.onboarding.google.GoogleFormsReader
import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.FORMS_READ_MAX_CHARS
import com.eventmanager.app.onboarding.google.FORMS_READ_MAX_PAGES
import com.eventmanager.app.onboarding.google.ReadResult
import com.eventmanager.app.onboarding.google.parseFormAddress
import kotlinx.coroutines.runBlocking
import java.net.URLDecoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** No test calls Google: every answer is canned in [FakeOnboardingHttp]. */
class GoogleFormsReaderTest {
    private val id = "1AbCdEfGhIjKlMnOpQrStUvWxYz_0123456789-ab"
    private val now = 1_797_084_000_000L + 3_600_000L

    /** Compact JSON and only what the parser reads: a busy form fits its bounds. Task 10 sends the same urls. */
    private val formUrl = "https://forms.googleapis.com/v1/forms/$id?prettyPrint=false" +
        "&fields=formId%2Cinfo%28title%2CdocumentTitle%29%2Citems%28itemId%2Ctitle%2CquestionItem%2CquestionGroupItem%29"
    private val responsesUrl = "https://forms.googleapis.com/v1/forms/$id/responses?pageSize=1000&prettyPrint=false" +
        "&fields=responses%28responseId%2CcreateTime%2ClastSubmittedTime%2Canswers%29%2CnextPageToken"

    private val form = """
        {"formId":"$id","info":{"title":"Bénévoles 2027","documentTitle":"Copie de Bénévoles"},
         "items":[
           {"itemId":"a1","title":"Prénom","questionItem":{"question":{"questionId":"1111aaaa","required":true,"textQuestion":{}}}},
           {"itemId":"a2","title":"Section deux","pageBreakItem":{}},
           {"itemId":"a3","title":"Disponibilités","questionGroupItem":{"questions":[
              {"questionId":"2222bbbb","rowQuestion":{"title":"Samedi"}},
              {"questionId":"3333cccc","rowQuestion":{"title":"Dimanche"}}],
              "grid":{"columns":{"type":"RADIO","options":[{"value":"Oui"},{"value":"Non"}]}}}},
           {"itemId":"a4","title":"Un mot d'accueil","textItem":{}},
           {"itemId":"a5","title":"Postes","questionItem":{"question":{"questionId":"4444dddd","choiceQuestion":{"type":"CHECKBOX"}}}},
           {"itemId":"a6","title":"Photo","imageItem":{"image":{}}},
           {"itemId":"a7","title":"CV","questionItem":{"question":{"questionId":"5555eeee","fileUploadQuestion":{}}}}
         ]}
    """.trimIndent()

    private fun response(rid: String, submitted: String, answers: String) =
        """{"responseId":"$rid","createTime":"$submitted","lastSubmittedTime":"$submitted","answers":{$answers}}"""

    private fun text(qid: String, vararg values: String) =
        """"$qid":{"questionId":"$qid","textAnswers":{"answers":[${values.joinToString(",") { """{"value":"$it"}""" }}]}}"""

    private fun page(vararg responses: String, token: String? = null) =
        """{"responses":[${responses.joinToString(",")}]${token?.let { ""","nextPageToken":"$it"""" }.orEmpty()}}"""

    private val lea = response("ACYDBNa", "2026-12-12T14:02:11.123456Z", text("1111aaaa", "Léa") + "," + text("4444dddd", "Bar", "Entrée"))
    private val noe = response("ACYDBNb", "2026-12-12T13:01:00Z", text("1111aaaa", "Noé"))

    private fun reader(http: FakeOnboardingHttp) = GoogleFormsReader(http) { now }

    private fun ok(result: ReadResult): ImportBatch = assertIs<ReadResult.Ok>(result).batch

    private fun failed(result: ReadResult): String = assertIs<ReadResult.Failed>(result).code

    private fun http(vararg pages: Pair<String, String>) = FakeOnboardingHttp(
        (listOf(formUrl to HttpReply(200, form)) + pages.map { it.first to HttpReply(200, it.second) }).toMap().toMutableMap(),
    )

    private fun decoded(url: String): String = URLDecoder.decode(url, "UTF-8")

    // Addresses

    @Test
    fun anEditingAddressGivesTheId() {
        assertEquals(FormAddress.Id(id), parseFormAddress("https://docs.google.com/forms/d/$id/edit"))
        assertEquals(FormAddress.Id(id), parseFormAddress("https://docs.google.com/forms/d/$id/edit#responses"))
        assertEquals(FormAddress.Id(id), parseFormAddress("https://docs.google.com/forms/u/1/d/$id/edit?usp=sharing"))
        assertEquals(FormAddress.Id(id), parseFormAddress("  <https://docs.google.com/forms/d/$id/edit>\n"))
        assertEquals(FormAddress.Id(id), parseFormAddress(id))
        assertEquals(FormAddress.Id(id), parseFormAddress(" $id "))
    }

    @Test
    fun anAnsweringLinkIsRecognisedAsSuch() {
        val published = "1FAIpQLSdAbCdEfGhIjKlMnOpQrStUvWxYz0123456789"
        assertEquals(FormAddress.PublishedLink, parseFormAddress("https://docs.google.com/forms/d/e/$published/viewform"))
        assertEquals(FormAddress.PublishedLink, parseFormAddress("https://docs.google.com/forms/d/e/$published/viewform?usp=sf_link"))
        assertEquals(FormAddress.PublishedLink, parseFormAddress("https://docs.google.com/forms/u/0/d/e/$published/formResponse"))
        assertEquals(FormAddress.PublishedLink, parseFormAddress("<https://docs.google.com/forms/d/e/$published/viewform>"))
        // The answering id pasted alone (56 characters starting with 1FAIpQL) is never tried as a form id.
        val bare = "1FAIpQLSd" + "A".repeat(47)
        assertEquals(56, bare.length)
        assertEquals(FormAddress.PublishedLink, parseFormAddress(bare))
        assertEquals(FormAddress.PublishedLink, parseFormAddress(" <$bare> "))
    }

    @Test
    fun aShortLinkIsAnAnsweringLink() {
        // forms.gle leads to the answering page, whose id the API refuses: it is explained like the answering link.
        assertEquals(FormAddress.PublishedLink, parseFormAddress("https://forms.gle/AbCdEf123456"))
        assertEquals(FormAddress.PublishedLink, parseFormAddress("forms.gle/AbCdEf123456"))
    }

    @Test
    fun anythingElseIsInvalid() {
        assertEquals(FormAddress.Invalid, parseFormAddress(""))
        assertEquals(FormAddress.Invalid, parseFormAddress("https://example.org"))
        assertEquals(FormAddress.Invalid, parseFormAddress("short_id"))
        assertEquals(FormAddress.Invalid, parseFormAddress("https://docs.google.com/forms/d/short/edit"))
        assertEquals(FormAddress.Invalid, parseFormAddress("https://docs.google.com/spreadsheets/d/$id/edit"))
        assertEquals(FormAddress.Invalid, parseFormAddress("https://forms.gle.example.org/AbCdEf"))
    }

    // Questions and answers

    @Test
    fun questionsComeFromItemsAndGrids() = runBlocking<Unit> {
        val batch = ok(reader(http(responsesUrl to page())).read(id, ""))
        assertEquals(OnboardingSourceKind.GOOGLE_FORMS, batch.kind)
        assertEquals(id, batch.sourceId)
        assertEquals("Bénévoles 2027", batch.title)
        assertTrue(batch.timestamped)
        assertEquals(
            listOf(
                OnboardingQuestion("1111aaaa", "Prénom"),
                OnboardingQuestion("2222bbbb", "Disponibilités / Samedi"),
                OnboardingQuestion("3333cccc", "Disponibilités / Dimanche"),
                OnboardingQuestion("4444dddd", "Postes"),
                OnboardingQuestion("5555eeee", "CV"),
            ),
            batch.questions,
        )
    }

    @Test
    fun aQuestionWithoutTitleGetsItsPosition() = runBlocking<Unit> {
        val untitled = """{"info":{"title":"T"},"items":[
            {"title":"Nom","questionItem":{"question":{"questionId":"q1"}}},
            {"title":"Section","pageBreakItem":{}},
            {"questionItem":{"question":{"questionId":"q2"}}},
            {"title":"Jours","questionGroupItem":{"questions":[{"questionId":"q3","rowQuestion":{"title":" "}}]}}]}"""
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(200, untitled), responsesUrl to HttpReply(200, "{}")))
        assertEquals(
            listOf(OnboardingQuestion("q1", "Nom"), OnboardingQuestion("q2", "Question 2"), OnboardingQuestion("q3", "Jours / Question 3")),
            ok(reader(http).read(id, "")).questions,
        )
    }

    @Test
    fun theDocumentTitleIsUsedWhenTheFormHasNone() = runBlocking<Unit> {
        val untitled = """{"formId":"$id","info":{"documentTitle":"Sans titre"}}"""
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(200, untitled), responsesUrl to HttpReply(200, "{}")))
        val batch = ok(reader(http).read(id, ""))
        assertEquals("Sans titre", batch.title)
        assertEquals(emptyList(), batch.questions)
        assertEquals(emptyList(), batch.responses)
        assertEquals("", batch.cursor)
    }

    @Test
    fun answersAreJoinedPerQuestion() = runBlocking<Unit> {
        val batch = ok(reader(http(responsesUrl to page(lea))).read(id, ""))
        val response = batch.responses.single()
        assertEquals("ACYDBNa", response.responseId)
        assertEquals(1_797_084_131_123L, response.receivedAt)
        assertEquals(listOf("1111aaaa" to "Léa", "4444dddd" to "Bar, Entrée"), response.answers)
    }

    @Test
    fun anUploadGivesItsFileName() = runBlocking<Unit> {
        val upload = response(
            "ACYDBNc", "2026-12-12T14:05:00Z",
            """"5555eeee":{"questionId":"5555eeee","fileUploadAnswers":{"answers":[""" +
                """{"fileId":"1zzzFile","fileName":"cv-lea.pdf","mimeType":"application/pdf"},""" +
                """{"fileId":"1yyyFile","fileName":"","mimeType":"image/png"}]}}""",
        )
        val http = http(responsesUrl to page(upload))
        val batch = ok(reader(http).read(id, ""))
        // A file without a name shows its Drive id; files are never downloaded.
        assertEquals(listOf("5555eeee" to "cv-lea.pdf, 1yyyFile"), batch.responses.single().answers)
        assertTrue(http.requested.none { "drive" in it })
    }

    @Test
    fun answersFollowTheFormOrderThenUnknownQuestionsByKey() = runBlocking<Unit> {
        val mixed = response(
            "ACYDBNd", "2026-12-12T14:06:00Z",
            text("99990000", "neuve") + "," + text("4444dddd", "Bar") + "," + text("12345678", "ancienne") + "," +
                text("3333cccc", "Non") + "," + text("1111aaaa", "Ana") + "," + text("2222bbbb", "Oui"),
        )
        val batch = ok(reader(http(responsesUrl to page(mixed))).read(id, ""))
        assertEquals(
            listOf("1111aaaa", "2222bbbb", "3333cccc", "4444dddd", "12345678", "99990000"),
            batch.responses.single().answers.map { it.first },
        )
    }

    @Test
    fun scaleDateTimeAndOtherAnswersStayAsGoogleGivesThem() = runBlocking<Unit> {
        val varied = response(
            "ACYDBNe", "2026-12-12T14:07:00Z",
            text("1111aaaa", "4") + "," + text("2222bbbb", "2027-03-14") + "," + text("3333cccc", "2027-03-14 18:30") + "," +
                text("4444dddd", "Bar", "Mon autre poste", "   ") + "," + text("5555eeee", ""),
        )
        val batch = ok(reader(http(responsesUrl to page(varied))).read(id, ""))
        assertEquals(
            listOf(
                "1111aaaa" to "4",
                "2222bbbb" to "2027-03-14",
                "3333cccc" to "2027-03-14 18:30",
                // The free text of "Autre" is one more value; a blank value is left out, an all-blank answer too.
                "4444dddd" to "Bar, Mon autre poste",
            ),
            batch.responses.single().answers,
        )
    }

    @Test
    fun responsesAreImportedOldestFirst() = runBlocking<Unit> {
        val batch = ok(reader(http(responsesUrl to page(lea, noe))).read(id, ""))
        assertEquals(listOf("ACYDBNb", "ACYDBNa"), batch.responses.map { it.responseId })
        assertEquals("1797084131123", batch.cursor)
    }

    @Test
    fun theCreationTimeIsUsedWithoutASubmissionTime() = runBlocking<Unit> {
        val created = """{"responseId":"ACYDBNf","createTime":"2026-12-12T14:00:00Z","answers":{}}"""
        val batch = ok(reader(http(responsesUrl to page(created))).read(id, ""))
        assertEquals(1_797_084_000_000L, batch.responses.single().receivedAt)
        assertEquals(emptyList(), batch.responses.single().answers)
    }

    // Pages and cursor

    @Test
    fun pagesAreFollowed() = runBlocking<Unit> {
        val second = "$responsesUrl&pageToken=tok%2Fen%3D%3D"
        val http = http(responsesUrl to page(lea, token = "tok/en=="), second to page(noe))
        val batch = ok(reader(http).read(id, ""))
        assertEquals(setOf("ACYDBNa", "ACYDBNb"), batch.responses.map { it.responseId }.toSet())
        assertEquals(listOf(formUrl, responsesUrl, second), http.requested)
        assertEquals("tok/en==", decoded(http.requested[2]).substringAfter("pageToken="))
    }

    @Test
    fun aFormThatNeverEndsIsRefused() = runBlocking<Unit> {
        // Google keeps answering with a next page: 40 pages at most, then a code, never a loop.
        val endless = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(200, form)))
        endless.replies[responsesUrl] = HttpReply(200, page(token = "again"))
        endless.replies["$responsesUrl&pageToken=again"] = HttpReply(200, page(token = "again"))
        assertEquals("TOO_BIG", failed(reader(endless).read(id, "")))
        assertEquals(40, FORMS_READ_MAX_PAGES)
        assertEquals(1 + 40, endless.requested.size)
    }

    @Test
    fun responsesBeyondTheTotalSizeAreRefused() = runBlocking<Unit> {
        // 80 MB of characters in one read (about 20 000 ordinary responses); a smaller bound here keeps the test light.
        assertEquals(80L * 1024 * 1024, FORMS_READ_MAX_CHARS)
        val big = "x".repeat(500)
        val http = http(
            responsesUrl to page(response("A1", "2026-12-12T14:00:00Z", text("1111aaaa", big)), token = "p2"),
            "$responsesUrl&pageToken=p2" to page(response("A2", "2026-12-12T14:00:00Z", text("1111aaaa", big))),
        )
        assertEquals("TOO_BIG", failed(GoogleFormsReader(http, 1000L) { now }.read(id, "")))
        assertIs<ReadResult.Ok>(GoogleFormsReader(http, 2000L) { now }.read(id, ""))
    }

    @Test
    fun theFilterStartsTenMinutesBeforeTheCursor() = runBlocking<Unit> {
        assertEquals(600_000L, FORMS_CURSOR_MARGIN_MS)
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(200, form)))
        val filtered = "$responsesUrl&filter=timestamp%20%3E%3D%202026-12-12T13%3A50%3A00Z"
        http.replies[filtered] = HttpReply(200, page(lea))
        val batch = ok(reader(http).read(id, "1797084000000"))
        assertEquals(filtered, http.requested[1])
        assertEquals("timestamp >= 2026-12-12T13:50:00Z", decoded(http.requested[1]).substringAfter("filter="))
        assertEquals("1797084131123", batch.cursor)
    }

    @Test
    fun theFilterIsKeptOnEveryPage() = runBlocking<Unit> {
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(200, form)))
        val filtered = "$responsesUrl&filter=timestamp%20%3E%3D%202026-12-12T13%3A50%3A00Z"
        http.replies[filtered] = HttpReply(200, page(lea, token = "p2"))
        http.replies["$filtered&pageToken=p2"] = HttpReply(200, page(noe))
        assertEquals(2, ok(reader(http).read(id, "1797084000000")).responses.size)
    }

    @Test
    fun noCursorMeansNoFilter() = runBlocking<Unit> {
        for (cursor in listOf("", "12:abc", "-5", "0")) {
            val http = http(responsesUrl to page(noe))
            ok(reader(http).read(id, cursor))
            assertFalse(http.requested.any { "filter=" in it }, cursor)
        }
    }

    @Test
    fun aCursorFromTheFutureIsIgnored() = runBlocking<Unit> {
        // A damaged cursor would otherwise hide every response forever: it reads everything again.
        val http = http(responsesUrl to page(noe))
        val batch = ok(reader(http).read(id, (now + 2 * 86_400_000L).toString()))
        assertFalse(http.requested.any { "filter=" in it })
        assertEquals("1797080460000", batch.cursor)
    }

    @Test
    fun theCursorNeverGoesBack() = runBlocking<Unit> {
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(200, form)))
        val old = response("old", "1970-01-01T00:00:01Z", text("1111aaaa", "Ana"))
        http.replies["$responsesUrl&filter=timestamp%20%3E%3D%201969-12-31T23%3A50%3A02Z"] = HttpReply(200, page(old))
        val batch = ok(reader(http).read(id, "2000"))
        assertEquals("2000", batch.cursor)
        assertEquals(listOf("old"), batch.responses.map { it.responseId })
    }

    // Errors

    @Test
    fun aRefusedFormSaysNoAccess() = runBlocking<Unit> {
        val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(403, """{"error":{"code":403,"status":"PERMISSION_DENIED"}}""")))
        assertEquals("NO_ACCESS", failed(reader(http).read(id, "")))
        assertEquals(listOf(formUrl), http.requested)
    }

    @Test
    fun aMissingScopeAsksForConsent() = runBlocking<Unit> {
        val scope = """{"error":{"code":403,"status":"PERMISSION_DENIED","details":[{"reason":"ACCESS_TOKEN_SCOPE_INSUFFICIENT"}]}}"""
        val http = http()
        http.replies[responsesUrl] = HttpReply(403, scope)
        assertEquals("NO_CONSENT", failed(reader(http).read(id, "")))
    }

    @Test
    fun aRefusedPageFailsTheWholeRead() = runBlocking<Unit> {
        val http = http(responsesUrl to page(lea, token = "p2"))
        http.replies["$responsesUrl&pageToken=p2"] = HttpReply(503, "<html>busy</html>")
        assertEquals("HTTP_503", failed(reader(http).read(id, "")))
    }

    @Test
    fun anUnknownFormIsNotFoundAndABadIdIsNeverAsked() = runBlocking<Unit> {
        assertEquals("NOT_FOUND", failed(reader(FakeOnboardingHttp()).read(id, "")))
        val http = FakeOnboardingHttp()
        assertEquals("BAD_ADDRESS", failed(reader(http).read("short", "")))
        assertEquals("BAD_ADDRESS", failed(reader(http).read("$id/../x", "")))
        assertEquals(emptyList(), http.requested)
    }

    @Test
    fun garbageIsABadShape() = runBlocking<Unit> {
        for (body in listOf("<html></html>", "[1,2]", """{"items":{}}""", """{"items":[1]}""")) {
            val http = FakeOnboardingHttp(mutableMapOf(formUrl to HttpReply(200, body)))
            assertEquals("BAD_SHAPE", failed(reader(http).read(id, "")), body)
        }
        for (body in listOf("<html></html>", """{"responses":{}}""", """{"responses":[1]}""", """{"responses":[{"responseId":"a","answers":[]}]}""")) {
            assertEquals("BAD_SHAPE", failed(reader(http(responsesUrl to body)).read(id, "")), body)
        }
    }
}
