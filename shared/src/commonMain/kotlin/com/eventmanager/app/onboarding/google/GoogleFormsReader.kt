package com.eventmanager.app.onboarding.google

import com.eventmanager.app.data.sync.AppLogger
import com.eventmanager.app.onboarding.ImportBatch
import com.eventmanager.app.onboarding.OnboardingLimits
import com.eventmanager.app.onboarding.OnboardingQuestion
import com.eventmanager.app.onboarding.OnboardingSourceKind
import com.eventmanager.app.onboarding.RawResponse
import com.eventmanager.app.onboarding.idBlank
import com.eventmanager.app.onboarding.idTrim
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private const val TAG = "OnboardingForms"

/** What a pasted Google Forms address is. */
sealed interface FormAddress {
    /** The editing page (`…/forms/d/{id}/edit`) or a bare id: the id the API reads. */
    data class Id(val formId: String) : FormAddress

    /** The answering link (`…/forms/d/e/…/viewform`, also `forms.gle/…`): its id is refused by the API. */
    data object PublishedLink : FormAddress

    data object Invalid : FormAddress
}

private const val ID = "[A-Za-z0-9_-]{20,}"
private val PUBLISHED = Regex("/forms/(?:u/\\d+/)?d/e/")
private val SHORT_LINK = Regex("^(?:https?://)?forms\\.gle/", RegexOption.IGNORE_CASE)
private val ADDRESS_ID = Regex("/forms/(?:u/\\d+/)?d/($ID)(?=[/?#]|$)")
private val BARE_ID = Regex("^$ID$")

/**
 * A pasted address, trimmed and without surrounding `<>`. `/forms/d/e/` anywhere and `forms.gle` short links are
 * [FormAddress.PublishedLink] (both lead to the answering page); `/forms/d/{id}` (also `/forms/u/{n}/d/{id}`) and a
 * bare id are [FormAddress.Id]; anything else is [FormAddress.Invalid].
 */
fun parseFormAddress(input: String): FormAddress {
    val text = input.trim().removePrefix("<").removeSuffix(">").trim()
    if (PUBLISHED.containsMatchIn(text) || SHORT_LINK.containsMatchIn(text)) return FormAddress.PublishedLink
    val id = ADDRESS_ID.find(text)?.groupValues?.get(1)
        ?: text.takeIf { BARE_ID.matches(it) }
        ?: return FormAddress.Invalid
    return FormAddress.Id(id)
}

/** Responses read from this time minus the margin, so a response Google stores late is still read. */
const val FORMS_CURSOR_MARGIN_MS = 600_000L

private const val PAGE_SIZE = 5000
private const val MAX_PAGES = 20

/** A cursor further ahead than this is damaged (it would hide every response): everything is read again. */
private const val FUTURE_CURSOR_MS = 86_400_000L

private val FILTER_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)

/** The parts of `forms.get` an import needs. */
data class FormsForm(val title: String, val questions: List<OnboardingQuestion>)

/** One page of `forms.responses.list`. [nextPageToken] "" on the last page. */
data class FormsPage(val responses: List<RawResponse>, val nextPageToken: String)

/**
 * The title and questions of a `forms.get` body, null for a body of another shape (not an object, `items` not a
 * list of objects). Title: `info.title`, else `info.documentTitle`. Each `questionItem` is one question keyed by
 * its `questionId` and labelled with the item's title; each row of a `questionGroupItem` (a grid) is one question
 * labelled `{item title} / {row title}`. Sections, page breaks, images, videos and questions without a title (or a
 * grid row without one) are not questions. Labels are trimmed and cut to [OnboardingLimits.QUESTION_LABEL]; at
 * most [OnboardingLimits.FIELDS] questions, a repeated id is kept once.
 */
fun parseFormsForm(body: JsonElement): FormsForm? {
    val root = body as? JsonObject ?: return null
    val info = root["info"] as? JsonObject
    val title = info?.string("title")?.takeUnless { idBlank(it) } ?: info?.string("documentTitle").orEmpty()
    val items = when (val raw = root["items"]) {
        null, JsonNull -> emptyList()
        is JsonArray -> raw.map { it as? JsonObject ?: return null }
        else -> return null
    }
    val questions = ArrayList<OnboardingQuestion>()
    val seen = HashSet<String>()
    fun add(key: String?, label: String) {
        if (key == null || idBlank(key) || idBlank(label) || questions.size >= OnboardingLimits.FIELDS) return
        if (seen.add(key)) questions += OnboardingQuestion(key, label.take(OnboardingLimits.QUESTION_LABEL))
    }
    for (item in items) {
        val itemTitle = idTrim(item.string("title").orEmpty())
        val single = (item["questionItem"] as? JsonObject)?.get("question") as? JsonObject
        if (single != null) {
            add(single.string("questionId"), itemTitle)
            continue
        }
        val group = (item["questionGroupItem"] as? JsonObject)?.get("questions") as? JsonArray ?: continue
        for (row in group) {
            val question = row as? JsonObject ?: continue
            val rowTitle = idTrim(((question["rowQuestion"] as? JsonObject)?.string("title")).orEmpty())
            if (rowTitle.isEmpty()) continue
            add(question.string("questionId"), if (itemTitle.isEmpty()) rowTitle else "$itemTitle / $rowTitle")
        }
    }
    return FormsForm(title, questions)
}

/**
 * The responses of one `forms.responses.list` page, null for a body of another shape (not an object, `responses`
 * not a list of objects, `answers` not an object). A response without `responseId` is left out. `receivedAt`:
 * `lastSubmittedTime`, else `createTime` (RFC 3339, milliseconds), else 0. Answers in the body's order, keyed by
 * question id: the values of `textAnswers.answers[].value`, then for a file the `fileName` of each
 * `fileUploadAnswers.answers[]` (its `fileId` when the name is blank; the file is never read), blank values left
 * out, the rest joined with `", "`. An answer with no value is left out. Checkbox answers and the free text of
 * "Autre" are values like the others; scale, date (`yyyy-MM-dd`) and time (`HH:mm`) answers are kept as Google
 * writes them.
 */
fun parseFormsResponses(body: JsonElement): FormsPage? {
    val root = body as? JsonObject ?: return null
    val list = when (val raw = root["responses"]) {
        null, JsonNull -> emptyList()
        is JsonArray -> raw.map { it as? JsonObject ?: return null }
        else -> return null
    }
    val responses = list.mapNotNull { response ->
        val answersObject = when (val raw = response["answers"]) {
            null, JsonNull -> JsonObject(emptyMap())
            is JsonObject -> raw
            else -> return null
        }
        val responseId = response.string("responseId")?.takeUnless { idBlank(it) } ?: return@mapNotNull null
        val receivedAt = parseFormsTime(response.string("lastSubmittedTime"))
            ?: parseFormsTime(response.string("createTime"))
            ?: 0L
        val answers = answersObject.mapNotNull { (key, answer) ->
            val values = answerValues(answer as? JsonObject ?: return@mapNotNull null)
            if (values.isEmpty()) null else key to values.joinToString(", ")
        }
        RawResponse(responseId, receivedAt, answers)
    }
    val token = root.string("nextPageToken")?.takeUnless { idBlank(it) }.orEmpty()
    return FormsPage(responses, token)
}

private fun answerValues(answer: JsonObject): List<String> {
    val texts = ((answer["textAnswers"] as? JsonObject)?.get("answers") as? JsonArray).orEmpty()
        .mapNotNull { (it as? JsonObject)?.string("value") }
    val files = ((answer["fileUploadAnswers"] as? JsonObject)?.get("answers") as? JsonArray).orEmpty()
        .mapNotNull { file ->
            val o = file as? JsonObject ?: return@mapNotNull null
            o.string("fileName")?.takeUnless { idBlank(it) } ?: o.string("fileId")
        }
    return (texts + files).filter { !idBlank(it) }
}

/** Milliseconds of an RFC 3339 time (`Z` or an offset, any fraction cut to milliseconds), null otherwise. */
fun parseFormsTime(text: String?): Long? {
    if (text.isNullOrBlank()) return null
    return try {
        OffsetDateTime.parse(text.trim(), DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant().toEpochMilli()
    } catch (e: Exception) {
        null
    }
}

/**
 * The batch of a form and the responses of all its pages, the part the server mirrors. Responses oldest first
 * (ties by `responseId`). Each response's answers follow the form's question order, then questions the form no
 * longer lists by key; both ties use UTF-16 order (a JavaScript sort), so the order never depends on how a body
 * was parsed (JavaScript moves integer-like keys first). [cursor]: the cursor the read started from (a positive
 * number of milliseconds, else ""); the batch cursor is the largest `receivedAt`, never below it, "" when both
 * are missing.
 */
fun formsBatch(formId: String, form: FormsForm, responses: List<RawResponse>, cursor: String): ImportBatch {
    val position = form.questions.withIndex().associate { (i, q) -> q.key to i }
    val ordered = responses
        .sortedWith(compareBy<RawResponse> { it.receivedAt }.thenBy { it.responseId })
        .map { response ->
            response.copy(
                answers = response.answers.sortedWith(
                    compareBy<Pair<String, String>> { position[it.first] ?: Int.MAX_VALUE }.thenBy { it.first },
                ),
            )
        }
    val from = cursor.toLongOrNull()?.takeIf { it > 0 } ?: 0L
    val latest = maxOf(from, ordered.maxOfOrNull { it.receivedAt } ?: 0L)
    return ImportBatch(
        kind = OnboardingSourceKind.GOOGLE_FORMS,
        sourceId = formId,
        title = form.title,
        questions = form.questions,
        responses = ordered,
        cursor = if (latest > 0L) latest.toString() else "",
        timestamped = true,
    )
}

/**
 * Reads a linked Google Forms: its questions, then its responses page after page. Logs carry the code and counts
 * only, never a title, a question or an answer.
 */
class GoogleFormsReader(private val http: OnboardingHttp, private val clock: () -> Long) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * [cursor]: the stored intake cursor, "" to read everything. It must come from `usableCursor`. A positive
     * number at most a day ahead of [clock] reads responses from that time minus [FORMS_CURSOR_MARGIN_MS];
     * anything else reads every response. At most 20 pages and [ONBOARDING_HTTP_MAX_BYTES] of responses in
     * all, beyond that `TOO_BIG`.
     */
    suspend fun read(formId: String, cursor: String): ReadResult {
        if (!BARE_ID.matches(formId)) return failed(BAD_ADDRESS)
        val base = "https://forms.googleapis.com/v1/forms/$formId"
        val formReply = http.get(base)
        if (formReply.status !in 200..299) return failed(googleErrorCode(formReply))
        val form = parse(formReply.body)?.let(::parseFormsForm) ?: return failed(BAD_SHAPE)

        val from = cursor.toLongOrNull()?.takeIf { it > 0 && it <= clock() + FUTURE_CURSOR_MS }
        var url = "$base/responses?pageSize=$PAGE_SIZE"
        if (from != null) url += "&filter=" + encode("timestamp >= " + FILTER_TIME.format(Instant.ofEpochMilli(from - FORMS_CURSOR_MARGIN_MS)))
        val responses = ArrayList<RawResponse>()
        var total = 0L
        var token = ""
        for (pageIndex in 0 until MAX_PAGES) {
            val reply = http.get(if (token.isEmpty()) url else "$url&pageToken=${encode(token)}")
            if (reply.status !in 200..299) return failed(googleErrorCode(reply))
            total += reply.body.length
            if (total > ONBOARDING_HTTP_MAX_BYTES) return failed(TOO_BIG)
            val page = parse(reply.body)?.let(::parseFormsResponses) ?: return failed(BAD_SHAPE)
            responses += page.responses
            token = page.nextPageToken
            if (token.isEmpty()) break
        }
        if (token.isNotEmpty()) return failed(TOO_BIG)

        val batch = formsBatch(formId, form, responses, from?.toString().orEmpty())
        AppLogger.d(TAG, "Read ${batch.responses.size} responses, ${batch.questions.size} questions")
        return ReadResult.Ok(batch)
    }

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private fun parse(body: String): JsonElement? = try {
        json.parseToJsonElement(body)
    } catch (e: Exception) {
        null
    }

    private fun failed(code: String): ReadResult {
        AppLogger.w(TAG, "Read failed: $code")
        return ReadResult.Failed(code)
    }

    private companion object {
        const val BAD_SHAPE = "BAD_SHAPE"
        const val BAD_ADDRESS = "BAD_ADDRESS"
        const val TOO_BIG = "TOO_BIG"
    }
}

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
